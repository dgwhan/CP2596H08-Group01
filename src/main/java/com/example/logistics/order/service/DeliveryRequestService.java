package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.OrderChangeRequest;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.ChangeType;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.order.dto.RecipientForm;
import com.example.logistics.order.repository.OrderChangeRequestRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.order.service.OrderChangeService.Change;
import com.example.logistics.order.service.OrderChangeService.ChangePreview;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * SND-3, EXE-4: KARGO đang giữ hàng thì Sender không tự đổi được nữa mà gửi yêu cầu.
 * Giao lại chỉ là lời nhắn cho lần giao sau nên có hiệu lực ngay; đổi người nhận và hoàn sớm chờ Dispatcher duyệt.
 */
@Service
@RequiredArgsConstructor
public class DeliveryRequestService {
    public static final int MAX_WAIT_DAYS = 7;
    private static final Set<OrderStatus> WITH_KARGO =
            EnumSet.of(OrderStatus.PICKED_UP, OrderStatus.IN_TRANSIT, OrderStatus.DELIVERY_FAILED);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ShipmentOrderRepository orders;
    private final OrderItemRepository items;
    private final OrderChangeRequestRepository requests;
    private final OrderChangeService changes;
    private final OrderStatusService statuses;
    private final SenderOrderAccess access;
    private final SenderService senders;
    private final UserAccountRepository users;
    private final AuditService audit;

    /** Hàng đang ở KARGO, không nằm trong chuyến nào và chưa có yêu cầu chờ duyệt. */
    public boolean canRequest(ShipmentOrder o) {
        return WITH_KARGO.contains(o.getStatus()) && !orders.isInTrip(o.getId())
                && !requests.existsByOrderIdAndStatus(o.getId(), RequestStatus.PENDING);
    }

    @Transactional
    public void redeliver(String email, String waybillNo, LocalDate from, String note) {
        ShipmentOrder o = requestable(email, waybillNo);
        if (o.getStatus() != OrderStatus.DELIVERY_FAILED) {
            throw new IllegalStateException("You can ask to deliver again only after a failed delivery.");
        }
        LocalDate today = LocalDate.now(VN);
        if (from == null || from.isBefore(today) || from.isAfter(today.plusDays(MAX_WAIT_DAYS))) {
            throw new IllegalArgumentException("Choose a delivery date within the next " + MAX_WAIT_DAYS + " days.");
        }
        String message = note == null || note.isBlank() ? "Deliver again" : Forms.required(note, 150, "Note");
        OrderChangeRequest r = request(o, email, ChangeType.REDELIVER, message, Map.of("from", DAY.format(from)));
        r.setStatus(RequestStatus.APPROVED);
        r.setDecidedAt(r.getCreatedAt());
        requests.save(r);
        statuses.addNote(o, r.getRequestedBy(), "Sender asked to deliver again from " + DAY.format(from));
    }

    /** Phí mới nếu đổi người nhận, chưa lưu gì. */
    @Transactional
    public ChangePreview previewRecipient(String email, String waybillNo, RecipientForm form) {
        return compare(requestable(email, waybillNo), form).preview();
    }

    @Transactional
    public void changeRecipient(String email, String waybillNo, RecipientForm form) {
        ShipmentOrder o = requestable(email, waybillNo);
        ChangePreview p = compare(o, form).preview();
        Map<String, Object> detail = p.toDetail();
        // nội dung mới, để áp dụng đúng những gì Sender đã gửi khi được duyệt
        detail.put("recipientName", form.getRecipientName().trim());
        detail.put("recipientPhone", form.getRecipientPhone());
        detail.put("deliveryWardCode", form.getDeliveryWardCode());
        detail.put("deliveryAddressLine", form.getDeliveryAddressLine().trim());
        detail.put("codAmount", form.getCodAmount() == null ? "0" : form.getCodAmount().toPlainString());
        OrderChangeRequest r = request(o, email, ChangeType.RECIPIENT, form.getReason(), detail);
        r.setFeeDiff(p.newTotal().subtract(p.oldTotal()));
        requests.save(r);
    }

    @Transactional
    public void returnEarly(String email, String waybillNo, String reason) {
        ShipmentOrder o = requestable(email, waybillNo);
        requests.save(request(o, email, ChangeType.RETURN, reason, null));
    }

    @Transactional
    public void withdraw(String email, String waybillNo) {
        ShipmentOrder o = access.own(senders.current(email), waybillNo);
        OrderChangeRequest r = requests.lockByOrder(o.getId(), RequestStatus.PENDING)
                .orElseThrow(() -> new IllegalStateException("This request was already answered."));
        r.setStatus(RequestStatus.CANCELLED);
        r.setDecidedAt(Instant.now());
    }

    @Transactional
    public void approve(String dispatcherEmail, Long id, String note) {
        OrderChangeRequest r = lockPending(id);
        ShipmentOrder o = r.getOrder();
        UserAccount actor = user(dispatcherEmail);
        requireWithKargo(o);
        if (r.getRequestType() == ChangeType.RETURN) {
            statuses.move(o, OrderStatus.RETURNING, actor, "Returned early at the sender's request: " + r.getReason());
        } else {
            RecipientForm f = recipient(r.getChangeDetail());
            Change c = compare(o, f);
            // phí tính theo bảng giá đã chốt trên đơn nên chỉ lệch khi cấu hình phụ phí hoặc mạng lưới vừa đổi
            if (c.preview().newTotal().compareTo(new BigDecimal(r.getChangeDetail().get("newFee").toString())) != 0) {
                throw new IllegalStateException("The fee has changed since the sender sent this request. Reject it and ask them to send it again.");
            }
            changes.apply(c, form(o, f));
            statuses.addNote(o, actor, "Delivery details updated at the sender's request");
        }
        decide(r, actor, RequestStatus.APPROVED, note == null || note.isBlank() ? null : Forms.required(note, 255, "Note"));
    }

    @Transactional
    public void reject(String dispatcherEmail, Long id, String reason) {
        String why = Forms.required(reason, 255, "Reason");
        decide(lockPending(id), user(dispatcherEmail), RequestStatus.REJECTED, why);
    }

    /** Lời nhắn giao lại còn giá trị theo đơn, cho Dispatcher lúc xếp chuyến và người đi giao. */
    @Transactional(readOnly = true)
    public Map<Long, String> redeliveryNotes(Collection<Long> orderIds) {
        Map<Long, String> notes = new HashMap<>();
        if (orderIds.isEmpty()) return notes;
        requests.redeliveries(orderIds).forEach(r -> notes.put(r.getOrder().getId(),
                "from " + r.getChangeDetail().get("from") + ". " + r.getReason()));
        return notes;
    }

    private Change compare(ShipmentOrder o, RecipientForm form) {
        return changes.compare(o, form(o, form));
    }

    private OrderForm form(ShipmentOrder o, RecipientForm recipient) {
        OrderForm f = OrderForm.of(o, items.findFirstByOrderIdOrderById(o.getId()).orElseThrow());
        recipient.copyTo(f);
        return f;
    }

    private static RecipientForm recipient(Map<String, Object> detail) {
        RecipientForm f = new RecipientForm();
        f.setRecipientName((String) detail.get("recipientName"));
        f.setRecipientPhone((String) detail.get("recipientPhone"));
        f.setDeliveryWardCode((String) detail.get("deliveryWardCode"));
        f.setDeliveryAddressLine((String) detail.get("deliveryAddressLine"));
        f.setCodAmount(new BigDecimal((String) detail.get("codAmount")));
        return f;
    }

    private OrderChangeRequest request(ShipmentOrder o, String email, ChangeType type, String reason, Map<String, Object> detail) {
        OrderChangeRequest r = new OrderChangeRequest();
        r.setOrder(o);
        r.setRequestedBy(user(email));
        r.setRequestType(type);
        r.setReason(Forms.required(reason, 255, "Reason"));
        r.setChangeDetail(detail);
        r.setStatus(RequestStatus.PENDING);
        r.setCreatedAt(Instant.now());
        return r;
    }

    private void decide(OrderChangeRequest r, UserAccount actor, RequestStatus result, String note) {
        r.setStatus(result);
        r.setDecidedBy(actor);
        r.setDecidedAt(Instant.now());
        r.setDecisionNote(note);
        audit.record(actor, "ORDER", r.getOrder().getId(), result.name() + "_" + r.getRequestType().name(),
                Map.of("status", RequestStatus.PENDING), Map.of("status", result, "requestId", r.getId()));
    }

    private ShipmentOrder requestable(String email, String waybillNo) {
        ShipmentOrder o = access.own(senders.current(email), waybillNo);
        requireWithKargo(o);
        if (requests.existsByOrderIdAndStatus(o.getId(), RequestStatus.PENDING)) {
            throw new IllegalStateException("KARGO is still reviewing your previous request for this order.");
        }
        return o;
    }

    private void requireWithKargo(ShipmentOrder o) {
        if (!WITH_KARGO.contains(o.getStatus()) || orders.isInTrip(o.getId())) {
            throw new IllegalStateException("Order " + o.getWaybillNo() + " is " + o.getStatus().getLabel().toLowerCase()
                    + " or already on a trip, so this can no longer be done.");
        }
    }

    // khóa đơn trước yêu cầu, cùng thứ tự với lúc Sender gửi và lúc xếp chuyến
    private OrderChangeRequest lockPending(Long id) {
        String waybillNo = requests.waybillNo(id).orElseThrow(() -> new IllegalArgumentException("Request not found."));
        orders.lockByWaybillNo(waybillNo).orElseThrow();
        OrderChangeRequest r = requests.lockById(id).orElseThrow();
        if (r.getStatus() != RequestStatus.PENDING) throw new IllegalStateException("This request was already answered.");
        return r;
    }

    private UserAccount user(String email) {
        return users.findByEmailIgnoreCase(email).orElseThrow();
    }
}
