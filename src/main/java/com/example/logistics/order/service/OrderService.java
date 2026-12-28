package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.exception.ApiException;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.OrderChangeRequest;
import com.example.logistics.entities.OrderFeeLine;
import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.OrderStatusHistory;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.Surcharge;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.ChangeType;
import com.example.logistics.entities.enums.FeeLineType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.entities.enums.SurchargeCondition;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.pricing.dto.QuoteRequest;
import com.example.logistics.pricing.dto.QuoteResponse;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.pricing.service.PricingService;
import com.example.logistics.sender.repository.OrderChangeRequestRepository;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** SND-2, SND-3: tạo, sửa, gửi, thay đổi, hủy đơn phía Sender; xác nhận hoặc từ chối phía Dispatcher (DSP-3, bước 1). */
@Service
@RequiredArgsConstructor
public class OrderService {
    static final String NO_PRICE_TABLE = "NO_EFFECTIVE_PRICE_TABLE";

    private final ShipmentOrderRepository orders;
    private final OrderItemRepository items;
    private final OrderFeeLineRepository fees;
    private final OrderStatusHistoryRepository history;
    private final SenderService senders;
    private final UserAccountRepository users;
    private final WardCatalogRepository wards;
    private final PricingService pricing;
    private final PriceTableRepository priceTables;
    private final SurchargeRepository surcharges;
    private final ApplicationEventPublisher events;
    private final OrderChangeRequestRepository changes;
    private final AuditService audit;

    /** {@code pricingProblem} khác null: đơn Nháp đã lưu nhưng chưa tính được phí. */
    public record Saved(String waybillNo, String pricingProblem) {}

    /** Đơn bị chặn gửi vì không có bảng giá hiệu lực, cần báo Accountant. */
    public record PriceTableMissing(String senderEmail, Long customerId) {}

    public record FieldChange(String field, String before, String after) {}

    public record FeeChange(String name, BigDecimal before, BigDecimal after) {}

    /** Bảng so sánh Sender xem trước khi xác nhận thay đổi. */
    public record ChangePreview(List<FieldChange> fields, List<FeeChange> fees, BigDecimal oldTotal, BigDecimal newTotal) {}

    private record Change(ShipmentOrder order, OrderItem item, QuoteResponse quote, ChangePreview preview) {}

    /** {@code waybillNo} null là tạo mới. {@code send} false thì giữ nguyên trạng thái Nháp hoặc Chờ xác nhận. */
    @Transactional
    public Saved save(String email, String waybillNo, OrderForm form, boolean send) {
        Customer sender = activeSender(email);
        ShipmentOrder o;
        OrderItem item;
        if (waybillNo == null) {
            o = new ShipmentOrder();
            o.setWaybillNo(orders.nextWaybillNo());
            o.setCustomer(sender);
            o.setCreatedBy(user(email));
            o.setStatus(OrderStatus.DRAFT);
            o.setFeeSettlement(FeeSettlement.SENDER_PAY);
            item = new OrderItem();
            item.setOrder(o);
        } else {
            o = editable(sender, waybillNo);
            item = items.findFirstByOrderIdOrderById(o.getId()).orElseThrow();
        }
        fill(o, item, form);
        return store(email, sender, o, item, send);
    }

    /** Gửi đơn Nháp đã lưu cho KARGO. Phí tính lại theo bảng giá hiện hành. */
    @Transactional
    public void send(String email, String waybillNo) {
        Customer sender = activeSender(email);
        ShipmentOrder o = editable(sender, waybillNo);
        if (o.getStatus() != OrderStatus.DRAFT) throw new IllegalStateException("This order was already sent.");
        if (o.getPickupDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("The pickup date has passed. Edit the order and choose a new date.");
        }
        store(email, sender, o, items.findFirstByOrderIdOrderById(o.getId()).orElseThrow(), true);
    }

    @Transactional
    public void cancel(String email, String waybillNo, String reason) {
        ShipmentOrder o = own(senders.current(email), waybillNo);
        if (!isEditable(o)) requireChangeable(o);
        String note = Forms.required(reason, 255, "Reason");
        UserAccount actor = user(email);
        OrderStatus before = o.getStatus();
        move(o, OrderStatus.CANCELLED, actor, note);
        audit.record(actor, "ORDER", o.getId(), "CANCEL", Map.of("status", before),
                Map.of("status", OrderStatus.CANCELLED, "reason", note));
    }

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
        fill(o, c.item(), form);
        applyFees(o, c.quote());
        fees.deleteByOrderId(o.getId());
        fees.saveAll(feeLines(o, c.quote()));

        OrderChangeRequest log = new OrderChangeRequest();
        log.setOrder(o);
        log.setRequestedBy(user(email));
        log.setRequestType(ChangeType.OTHER);
        log.setReason(why);
        log.setChangeDetail(Map.of("fields", p.fields(), "oldFee", p.oldTotal(), "newFee", p.newTotal()));
        log.setFeeDiff(p.newTotal().subtract(p.oldTotal()));
        log.setStatus(RequestStatus.APPROVED); // không qua bước duyệt
        log.setCreatedAt(Instant.now());
        log.setDecidedAt(log.getCreatedAt());
        changes.save(log);
    }

    private Change prepareChange(String email, String waybillNo, OrderForm form) {
        ShipmentOrder o = own(activeSender(email), waybillNo);
        requireChangeable(o);
        OrderItem item = items.findFirstByOrderIdOrderById(o.getId()).orElseThrow();
        form.keepPickup(o);
        // điền vào bản nháp rời để xem trước không làm đổi đơn thật
        ShipmentOrder draft = new ShipmentOrder();
        OrderItem draftItem = new OrderItem();
        fill(draft, draftItem, form);

        Map<String, String> before = describe(o, item);
        Map<String, String> after = describe(draft, draftItem);
        List<FieldChange> changed = before.keySet().stream()
                .filter(k -> !Objects.equals(before.get(k), after.get(k)))
                .map(k -> new FieldChange(k, before.get(k), after.get(k))).toList();
        if (changed.isEmpty()) throw new IllegalArgumentException("You have not changed anything on this order.");

        QuoteResponse quote = pricing.requote(o, toQuote(draft, draftItem));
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

    @Transactional
    public void confirm(String dispatcherEmail, String waybillNo) {
        move(pending(waybillNo), OrderStatus.CONFIRMED, user(dispatcherEmail), null);
    }

    @Transactional
    public void reject(String dispatcherEmail, String waybillNo, String reason) {
        ShipmentOrder o = pending(waybillNo);
        o.setRejectReason(Forms.required(reason, 255, "Reason"));
        move(o, OrderStatus.REJECTED, user(dispatcherEmail), o.getRejectReason());
    }

    /** Đổi trạng thái và ghi hành trình. Gọi trong transaction của nghiệp vụ đổi trạng thái. */
    public void move(ShipmentOrder o, OrderStatus to, UserAccount actor, String note) {
        if (!o.getStatus().canMoveTo(to)) {
            throw new IllegalStateException("Order " + o.getWaybillNo() + " is " + o.getStatus().getLabel().toLowerCase()
                    + " and cannot become " + to.getLabel().toLowerCase() + ".");
        }
        record(o, o.getStatus(), to, actor, note);
        o.setStatus(to);
    }

    /** Ghi một sự kiện vào hành trình mà không đổi trạng thái. */
    public void addNote(ShipmentOrder o, UserAccount actor, String note) {
        record(o, o.getStatus(), o.getStatus(), actor, note);
    }

    private Saved store(String email, Customer sender, ShipmentOrder o, OrderItem item, boolean send) {
        boolean isNew = o.getId() == null;
        // đơn đang Chờ xác nhận mà sửa thì cũng phải tính được phí
        boolean mustPrice = send || o.getStatus() == OrderStatus.PENDING;
        QuoteResponse quote = null;
        String problem = null;
        try {
            quote = pricing.quote(email, toQuote(o, item));
        } catch (ApiException e) {
            if (mustPrice) throw blocked(e, email, sender);
            problem = e.getMessage();
        }
        o.setContract(SenderService.hasRunningContract(sender, o.getPickupDate()) ? sender.getContract() : null);
        applyFees(o, quote);

        OrderStatus before = isNew ? null : o.getStatus();
        if (send) o.setStatus(OrderStatus.PENDING);
        orders.save(o);
        items.save(item);
        if (!isNew) fees.deleteByOrderId(o.getId());
        if (quote != null) fees.saveAll(feeLines(o, quote));
        if (before != o.getStatus()) record(o, before, o.getStatus(), user(email), null);
        return new Saved(o.getWaybillNo(), problem);
    }

    private ApiException blocked(ApiException e, String email, Customer sender) {
        if (!NO_PRICE_TABLE.equals(e.getCode())) return e;
        events.publishEvent(new PriceTableMissing(email, sender.getId()));
        return new ApiException(e.getCode(), e.getMessage() + " KARGO accounting has been notified.", e.getStatus());
    }

    private void fill(ShipmentOrder o, OrderItem item, OrderForm f) {
        WardCatalog pickup = ward(f.getPickupWardCode(), "pickup");
        WardCatalog delivery = ward(f.getDeliveryWardCode(), "delivery");
        o.setPickupContact(f.getPickupContact().trim());
        o.setPickupPhone(f.getPickupPhone());
        o.setPickupWard(pickup);
        o.setFromZone(pickup.getZone());
        o.setPickupAddressLine(f.getPickupAddressLine().trim());
        o.setPickupDate(f.getPickupDate());
        o.setPickupSlot(f.getPickupSlot());
        o.setRecipientName(f.getRecipientName().trim());
        o.setRecipientPhone(f.getRecipientPhone());
        o.setDeliveryWard(delivery);
        o.setToZone(delivery.getZone());
        o.setDeliveryAddressLine(f.getDeliveryAddressLine().trim());
        o.setServiceType(f.getServiceType());
        o.setFragile(f.isFragile());
        o.setCodAmount(f.getCodAmount() == null ? BigDecimal.ZERO : f.getCodAmount());
        o.setPackageCount(f.getQuantity().shortValue());
        item.setItemType(f.getGoodsType().name());
        item.setDescription(f.getDescription());
        item.setQuantity(f.getQuantity());
        item.setWeightKg(f.getWeightKg());
        item.setLengthCm(f.getLengthCm());
        item.setWidthCm(f.getWidthCm());
        item.setHeightCm(f.getHeightCm());
        item.setDeclaredValue(f.getDeclaredValue());
        o.setActualWeightKg(f.getWeightKg().multiply(BigDecimal.valueOf(f.getQuantity())));
    }

    private static QuoteRequest toQuote(ShipmentOrder o, OrderItem i) {
        return new QuoteRequest(o.getPickupWard().getCode(), o.getPickupAddressLine(),
                o.getDeliveryWard().getCode(), o.getDeliveryAddressLine(), o.getPickupDate(),
                o.getPickupSlot().name(), o.getServiceType(),
                List.of(new QuoteRequest.Item(i.getItemType(), i.getQuantity(), i.getWeightKg(),
                        i.getLengthCm(), i.getWidthCm(), i.getHeightCm(), i.getDeclaredValue())),
                o.isFragile() ? Set.of(SurchargeCondition.FRAGILE.name()) : Set.of(), o.getCodAmount());
    }

    /** Chụp lại phí lúc lưu để sửa bảng giá sau này không làm đổi đơn cũ. */
    private void applyFees(ShipmentOrder o, QuoteResponse q) {
        boolean priced = q != null;
        o.setPriceTable(priced ? priceTables.getReferenceById(q.priceTable().id()) : null);
        o.setChargeableWeightKg(priced ? q.weights().chargeableKg() : o.getActualWeightKg());
        o.setShippingFee(BigDecimal.valueOf(priced ? q.transportFeeVnd() : 0));
        o.setSurchargeTotal(BigDecimal.valueOf(priced ? q.totalVnd() + q.discountVnd() - q.transportFeeVnd() : 0));
        o.setDiscountAmount(BigDecimal.valueOf(priced ? q.discountVnd() : 0));
        o.setTotalFee(BigDecimal.valueOf(priced ? q.totalVnd() : 0));
    }

    private List<OrderFeeLine> feeLines(ShipmentOrder o, QuoteResponse q) {
        Map<String, Surcharge> byCode = surcharges
                .findByPriceTableIdAndIsActiveTrueOrderByCode(q.priceTable().id()).stream()
                .collect(Collectors.toMap(Surcharge::getCode, Function.identity()));
        return q.feeLines().stream().map(l -> {
            OrderFeeLine line = new OrderFeeLine();
            line.setOrder(o);
            line.setLineType(FeeLineType.valueOf(l.lineType()));
            if (line.getLineType() == FeeLineType.SURCHARGE) line.setSurcharge(byCode.get(l.code()));
            line.setDescription(l.name());
            line.setAmount(BigDecimal.valueOf(l.amountVnd()));
            return line;
        }).toList();
    }

    private void record(ShipmentOrder o, OrderStatus from, OrderStatus to, UserAccount actor, String note) {
        OrderStatusHistory h = new OrderStatusHistory();
        h.setOrder(o);
        h.setActor(actor);
        h.setFromStatus(from);
        h.setToStatus(to);
        h.setChangedAt(Instant.now());
        h.setNote(note);
        history.save(h);
    }

    private Customer activeSender(String email) {
        Customer sender = senders.current(email);
        if (!SenderService.canCreateOrder(sender)) {
            throw new IllegalStateException("Your account is suspended, so you cannot create or send orders.");
        }
        return sender;
    }

    private WardCatalog ward(String code, String label) {
        return wards.findByCodeIgnoreCaseAndIsActiveTrue(code).filter(w -> w.getZone() != null)
                .orElseThrow(() -> new IllegalArgumentException("Choose a valid " + label + " ward."));
    }

    // khóa dòng: Sender sửa hoặc hủy không chạy chồng lên lúc Dispatcher xác nhận
    private ShipmentOrder own(Customer sender, String waybillNo) {
        return orders.lockByWaybillNo(waybillNo)
                .filter(x -> x.getCustomer().getId().equals(sender.getId()))
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
    }

    private ShipmentOrder editable(Customer sender, String waybillNo) {
        ShipmentOrder o = own(sender, waybillNo);
        if (!isEditable(o)) {
            throw new IllegalStateException("This order is already " + o.getStatus().getLabel().toLowerCase()
                    + ". Only draft and pending orders can be changed here.");
        }
        return o;
    }

    /** Từ Đã xác nhận trở đi phải đi theo SND-3. */
    public static boolean isEditable(ShipmentOrder o) {
        return o.getStatus() == OrderStatus.DRAFT || o.getStatus() == OrderStatus.PENDING;
    }

    /** SND-3: Đã xác nhận và không có điểm dừng nào đang chờ trong chuyến. Lấy hụt thì được đổi hoặc hủy lại. */
    public boolean isChangeable(ShipmentOrder o) {
        return o.getStatus() == OrderStatus.CONFIRMED && !orders.isInTrip(o.getId());
    }

    private void requireChangeable(ShipmentOrder o) {
        if (!isChangeable(o)) {
            throw new IllegalStateException(
                    "This order can no longer be changed or cancelled here. Please contact KARGO directly.");
        }
    }

    private ShipmentOrder pending(String waybillNo) {
        ShipmentOrder o = orders.lockByWaybillNo(waybillNo)
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
        if (o.getStatus() != OrderStatus.PENDING) {
            throw new IllegalStateException("Order " + waybillNo + " is no longer waiting for confirmation.");
        }
        return o;
    }

    private UserAccount user(String email) {
        return users.findByEmailIgnoreCase(email).orElseThrow();
    }
}
