package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.service.OrderService;
import com.example.logistics.sender.dto.*;
import com.example.logistics.sender.repository.OrderChangeRequestRepository;
import com.example.logistics.sender.repository.SenderAccountRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class OrderChangeApiService {
    private final OrderChangeRequestRepository requests;
    private final ShipmentOrderRepository orders;
    private final SenderAccountRepository senders;
    private final UserAccountRepository users;
    private final WardCatalogRepository wards;
    private final OrderService orderService;

    @Transactional
    public OrderChangeRequestDto submit(String email, String waybill, CreateOrderChangeRequest input) {
        SenderAccount sender = senders.findByLoginEmail(email).orElseThrow();
        ShipmentOrder order = orders.findByWaybillNoAndCustomerId(waybill, sender.getCustomer().getId())
                .orElseThrow(() -> failure("ORDER_NOT_FOUND", "Không tìm thấy đơn hàng.", HttpStatus.NOT_FOUND));
        if (requests.existsByOrderIdAndStatus(order.getId(), RequestStatus.PENDING))
            throw failure("PENDING_REQUEST_EXISTS", "Đơn đang có yêu cầu chờ duyệt.", HttpStatus.CONFLICT);
        validateRequestAllowed(order, input.requestType(), input.changes() == null ? Map.of() : input.changes());

        OrderChangeRequest request = new OrderChangeRequest();
        request.setOrder(order);
        request.setRequestedBy(users.findByEmailIgnoreCase(email).orElseThrow());
        request.setRequestType(input.requestType());
        request.setReason(input.reason().trim());
        request.setChangeDetail(input.changes() == null ? Map.of() : Map.copyOf(input.changes()));
        request.setStatus(RequestStatus.PENDING);
        request.setCreatedAt(Instant.now());
        return dto(requests.save(request));
    }

    @Transactional(readOnly = true)
    public List<OrderChangeRequestDto> senderHistory(String email, String waybill) {
        SenderAccount sender = senders.findByLoginEmail(email).orElseThrow();
        ShipmentOrder order = orders.findByWaybillNoAndCustomerId(waybill, sender.getCustomer().getId())
                .orElseThrow(() -> failure("ORDER_NOT_FOUND", "Không tìm thấy đơn hàng.", HttpStatus.NOT_FOUND));
        return requests.findByOrderIdOrderByIdDesc(order.getId()).stream().map(this::dto).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderChangeRequestDto> pending() {
        return requests.findByStatusOrderByIdAsc(RequestStatus.PENDING).stream().map(this::dto).toList();
    }

    @Transactional(readOnly = true)
    public OrderChangeRequestDto detail(Long id) {
        return requests.findDetailById(id).map(this::dto)
                .orElseThrow(() -> failure("CHANGE_REQUEST_NOT_FOUND", "Không tìm thấy yêu cầu.", HttpStatus.NOT_FOUND));
    }

    @Transactional
    public OrderChangeRequestDto decide(String email, Long id, boolean approve, String note) {
        OrderChangeRequest request = requests.lockById(id)
                .orElseThrow(() -> failure("CHANGE_REQUEST_NOT_FOUND", "Không tìm thấy yêu cầu.", HttpStatus.NOT_FOUND));
        if (request.getStatus() != RequestStatus.PENDING)
            throw failure("REQUEST_ALREADY_DECIDED", "Yêu cầu đã được xử lý.", HttpStatus.CONFLICT);
        UserAccount decidedBy = users.findByEmailIgnoreCase(email).orElseThrow();
        if (approve) apply(request, decidedBy);
        request.setStatus(approve ? RequestStatus.APPROVED : RequestStatus.REJECTED);
        request.setDecidedBy(decidedBy);
        request.setDecidedAt(Instant.now());
        request.setDecisionNote(note == null ? null : note.trim());
        return dto(request);
    }

    private void validateRequestAllowed(ShipmentOrder order, ChangeType type, Map<String, Object> changes) {
        OrderStatus status = order.getStatus();
        boolean prePickup = status == OrderStatus.CONFIRMED;
        boolean postPickup = status == OrderStatus.PICKED_UP || status == OrderStatus.IN_TRANSIT
                || status == OrderStatus.OUT_FOR_DELIVERY;
        if (!prePickup && !postPickup)
            throw failure("ORDER_STATE_NOT_CHANGEABLE", "Trạng thái đơn không cho phép đổi hoặc hủy.", HttpStatus.CONFLICT);
        if (type == ChangeType.CANCEL) {
            if (postPickup) throw failure("RETURN_FEE_UNAVAILABLE", "Chưa có cấu hình phí chặng hoàn.", HttpStatus.UNPROCESSABLE_ENTITY);
            return;
        }
        Set<String> allowed = prePickup
                ? Set.of("recipientName", "recipientPhone", "deliveryAddressLine", "deliveryWardCode", "pickupDate", "pickupSlot", "codAmountVnd")
                : Set.of("recipientName", "recipientPhone", "codAmountVnd");
        if (changes.isEmpty() || !allowed.containsAll(changes.keySet()))
            throw failure("INVALID_CHANGE_FIELDS", "Có trường không được phép đổi ở trạng thái hiện tại.", HttpStatus.BAD_REQUEST);
        if (changes.containsKey("codAmountVnd")) {
            if (order.isHoldFromRecon()) throw failure("RECONCILIATION_CLOSED", "Không thể đổi COD sau khi chốt đối soát.", HttpStatus.CONFLICT);
            throw failure("REQUOTE_REQUIRED", "Cần tính lại phí COD trước khi gửi yêu cầu đổi.", HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    private void apply(OrderChangeRequest request, UserAccount decidedBy) {
        ShipmentOrder order = request.getOrder();
        if (request.getRequestType() == ChangeType.CANCEL) {
            orderService.move(order, OrderStatus.CANCELLED, decidedBy, request.getReason());
            order.setHoldFromRecon(true);
            return;
        }
        Map<String, Object> changes = request.getChangeDetail() == null ? Map.of() : request.getChangeDetail();
        if (changes.containsKey("recipientName")) order.setRecipientName(string(changes, "recipientName"));
        if (changes.containsKey("recipientPhone")) order.setRecipientPhone(string(changes, "recipientPhone"));
        if (changes.containsKey("deliveryAddressLine")) order.setDeliveryAddressLine(string(changes, "deliveryAddressLine"));
        if (changes.containsKey("deliveryWardCode")) {
            WardCatalog ward = wards.findByCodeIgnoreCaseAndIsActiveTrue(string(changes, "deliveryWardCode"))
                    .orElseThrow(() -> failure("WARD_NOT_FOUND", "Không tìm thấy xã/phường giao hàng.", HttpStatus.NOT_FOUND));
            if (ward.getZone() == null) throw failure("WARD_ZONE_NOT_CONFIGURED", "Xã/phường chưa có vùng giá.", HttpStatus.UNPROCESSABLE_ENTITY);
            order.setDeliveryWard(ward);
            order.setToZone(ward.getZone());
        }
        if (changes.containsKey("pickupDate")) order.setPickupDate(java.time.LocalDate.parse(string(changes, "pickupDate")));
        if (changes.containsKey("pickupSlot")) order.setPickupSlot(slot(string(changes, "pickupSlot")));
    }

    private PickupSlot slot(String value) {
        try {
            return PickupSlot.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw failure("INVALID_CHANGE_FIELDS", "Giá trị pickupSlot không hợp lệ.", HttpStatus.BAD_REQUEST);
        }
    }

    private String string(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof String s) || s.isBlank()) throw failure("INVALID_CHANGE_FIELDS", "Giá trị " + key + " không hợp lệ.", HttpStatus.BAD_REQUEST);
        return s.trim();
    }

    private OrderChangeRequestDto dto(OrderChangeRequest r) {
        return new OrderChangeRequestDto(r.getId(), r.getOrder().getWaybillNo(), r.getRequestType(), r.getStatus(),
                r.getReason(), r.getChangeDetail(), r.getFeeDiff(), r.getDecisionNote(),
                r.getCreatedAt(), r.getDecidedAt());
    }

    private ApiException failure(String code, String message, HttpStatus status) {
        return new ApiException(code, message, status);
    }
}
