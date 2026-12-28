package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.OrderChangeRequest;
import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.ChangeType;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.order.repository.OrderChangeRequestRepository;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.pricing.dto.QuoteResponse;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** SND-3: đổi thông tin hoặc hủy đơn. Đơn Đã xác nhận chỉ đổi được khi không chờ trong chuyến nào. */
@Service
@RequiredArgsConstructor
public class OrderChangeService {
    private final ShipmentOrderRepository orders;
    private final OrderItemRepository items;
    private final OrderFeeLineRepository fees;
    private final OrderChangeRequestRepository changes;
    private final SenderService senders;
    private final UserAccountRepository users;
    private final SenderOrderAccess access;
    private final OrderFeeService feeService;
    private final OrderStatusService statuses;
    private final AuditService audit;

    public record FieldChange(String field, String before, String after) {}

    public record FeeChange(String name, BigDecimal before, BigDecimal after) {}

    /** Bảng so sánh Sender xem trước khi xác nhận thay đổi. */
    public record ChangePreview(List<FieldChange> fields, List<FeeChange> fees, BigDecimal oldTotal, BigDecimal newTotal) {
        /** Phần lưu vào order_change_request để hiện lại trong lịch sử. */
        Map<String, Object> toDetail() {
            return new HashMap<>(Map.of("fields", fields, "oldFee", oldTotal, "newFee", newTotal));
        }
    }

    record Change(ShipmentOrder order, OrderItem item, QuoteResponse quote, ChangePreview preview) {}

    /** SND-3: kiểm tra và tính lại phí cho đơn Đã xác nhận, chưa lưu gì. */
    @Transactional
    public ChangePreview previewChange(String email, String waybillNo, OrderForm form) {
        return prepareChange(email, waybillNo, form).preview();
    }

    /** SND-3: áp dụng ngay, phí mới thay phí cũ trên đơn. */
    @Transactional
    public void change(String email, String waybillNo, OrderForm form, String reason) {
        String why = Forms.required(reason, 255, "Reason");
        Change c = prepareChange(email, waybillNo, form);
        ShipmentOrder o = c.order();
        ChangePreview p = c.preview();
        apply(c, form);

        OrderChangeRequest log = new OrderChangeRequest();
        log.setOrder(o);
        log.setRequestedBy(user(email));
        log.setRequestType(ChangeType.OTHER);
        log.setReason(why);
        log.setChangeDetail(p.toDetail());
        log.setFeeDiff(p.newTotal().subtract(p.oldTotal()));
        log.setStatus(RequestStatus.APPROVED); // không qua bước duyệt
        log.setCreatedAt(Instant.now());
        log.setDecidedAt(log.getCreatedAt());
        changes.save(log);
    }

    @Transactional
    public void cancel(String email, String waybillNo, String reason) {
        ShipmentOrder o = access.own(senders.current(email), waybillNo);
        if (!o.getStatus().isEditable()) requireChangeable(o);
        String note = Forms.required(reason, 255, "Reason");
        UserAccount actor = user(email);
        OrderStatus before = o.getStatus();
        statuses.move(o, OrderStatus.CANCELLED, actor, note);
        audit.record(actor, "ORDER", o.getId(), "CANCEL", Map.of("status", before),
                Map.of("status", OrderStatus.CANCELLED, "reason", note));
    }

    /** SND-3: Đã xác nhận và không có điểm dừng nào đang chờ trong chuyến. Lấy hụt thì được đổi hoặc hủy lại. */
    public boolean isChangeable(ShipmentOrder o) {
        return o.getStatus() == OrderStatus.CONFIRMED && !orders.isInTrip(o.getId());
    }

    private Change prepareChange(String email, String waybillNo, OrderForm form) {
        ShipmentOrder o = access.own(access.activeSender(email), waybillNo);
        requireChangeable(o);
        form.keepPickup(o);
        return compare(o, form);
    }

    /** Ghi nội dung và phí mới lên đơn. */
    void apply(Change c, OrderForm form) {
        feeService.fill(c.order(), c.item(), form);
        feeService.applyFees(c.order(), c.quote());
        feeService.replaceLines(c.order(), c.quote());
    }

    /** So sánh đơn với nội dung mới và tính lại phí, chưa lưu gì. */
    Change compare(ShipmentOrder o, OrderForm form) {
        OrderItem item = items.findFirstByOrderIdOrderById(o.getId()).orElseThrow();
        // điền vào bản nháp rời để xem trước không làm đổi đơn thật
        ShipmentOrder draft = new ShipmentOrder();
        OrderItem draftItem = new OrderItem();
        feeService.fill(draft, draftItem, form);

        Map<String, String> before = describe(o, item);
        Map<String, String> after = describe(draft, draftItem);
        List<FieldChange> changed = before.keySet().stream()
                .filter(k -> !Objects.equals(before.get(k), after.get(k)))
                .map(k -> new FieldChange(k, before.get(k), after.get(k))).toList();
        if (changed.isEmpty()) throw new IllegalArgumentException("You have not changed anything on this order.");

        QuoteResponse quote = feeService.requote(o, draft, draftItem);
        return new Change(o, item, quote, new ChangePreview(changed, compareFees(o, quote),
                o.getTotalFee(), BigDecimal.valueOf(quote.totalVnd())));
    }

    private List<FeeChange> compareFees(ShipmentOrder o, QuoteResponse quote) {
        Map<String, BigDecimal> before = new LinkedHashMap<>();
        Map<String, BigDecimal> after = new LinkedHashMap<>();
        fees.findByOrderIdOrderById(o.getId())
                .forEach(l -> before.merge(l.getDescription(), l.getAmount(), BigDecimal::add));
        quote.feeLines().forEach(l -> after.merge(l.name(), BigDecimal.valueOf(l.amountVnd()), BigDecimal::add));
        Set<String> names = new LinkedHashSet<>(before.keySet());
        names.addAll(after.keySet());
        return names.stream().map(n -> new FeeChange(n, before.getOrDefault(n, BigDecimal.ZERO),
                after.getOrDefault(n, BigDecimal.ZERO))).toList();
    }

    /** Các trường SND-3 cho đổi, ở dạng chữ để so sánh và lưu lịch sử. */
    private static Map<String, String> describe(ShipmentOrder o, OrderItem i) {
        WardCatalog ward = o.getDeliveryWard();
        Map<String, String> m = new LinkedHashMap<>();
        m.put("Recipient name", o.getRecipientName());
        m.put("Recipient phone", o.getRecipientPhone());
        m.put("Delivery ward", ward.getName() + ", " + ward.getProvince().getName());
        m.put("Delivery address", o.getDeliveryAddressLine());
        m.put("Pickup date", o.getPickupDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        m.put("Pickup time", o.getPickupSlot() == null ? null : o.getPickupSlot().getLabel());
        m.put("Goods type", GoodsType.valueOf(i.getItemType()).getLabel());
        m.put("Description", i.getDescription());
        m.put("Number of packages", i.getQuantity().toString());
        m.put("Weight per package (kg)", plain(i.getWeightKg()));
        m.put("Length per package (cm)", plain(i.getLengthCm()));
        m.put("Width per package (cm)", plain(i.getWidthCm()));
        m.put("Height per package (cm)", plain(i.getHeightCm()));
        m.put("Declared value", vnd(i.getDeclaredValue()));
        m.put("Fragile", o.isFragile() ? "Yes" : "No");
        m.put("Service", o.getServiceType() == ServiceType.EXPRESS ? "Express" : "Standard");
        m.put("COD", vnd(o.getCodAmount()));
        return m;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }

    private static String vnd(BigDecimal v) {
        return v == null ? null : String.format(Locale.US, "%,.0f ₫", v);
    }

    private void requireChangeable(ShipmentOrder o) {
        if (!isChangeable(o)) {
            throw new IllegalStateException(
                    "This order can no longer be changed or cancelled here. Please contact KARGO directly.");
        }
    }

    private UserAccount user(String email) {
        return users.findByEmailIgnoreCase(email).orElseThrow();
    }
}
