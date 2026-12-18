package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.exception.ApiException;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.OrderFeeLine;
import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.OrderStatusHistory;
import com.example.logistics.entities.SenderAccount;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.Surcharge;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.FeeLineType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.OrderStatus;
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
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** SND-2: tạo, sửa, gửi, hủy đơn phía Sender; xác nhận hoặc từ chối phía Dispatcher (DSP-3, bước 1). */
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

    /** {@code pricingProblem} khác null: đơn Nháp đã lưu nhưng chưa tính được phí. */
    public record Saved(String waybillNo, String pricingProblem) {}

    /** Đơn bị chặn gửi vì không có bảng giá hiệu lực, cần báo Accountant. */
    public record PriceTableMissing(String senderEmail, Long customerId) {}

    /** {@code waybillNo} null là tạo mới. {@code send} false thì giữ nguyên trạng thái Nháp hoặc Chờ xác nhận. */
    @Transactional
    public Saved save(String email, String waybillNo, OrderForm form, boolean send) {
        SenderAccount sender = activeSender(email);
        ShipmentOrder o;
        OrderItem item;
        if (waybillNo == null) {
            o = new ShipmentOrder();
            o.setWaybillNo(orders.nextWaybillNo());
            o.setCustomer(sender.getCustomer());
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
        SenderAccount sender = activeSender(email);
        ShipmentOrder o = editable(sender, waybillNo);
        if (o.getStatus() != OrderStatus.DRAFT) throw new IllegalStateException("This order was already sent.");
        if (o.getPickupDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("The pickup date has passed. Edit the order and choose a new date.");
        }
        store(email, sender, o, items.findFirstByOrderIdOrderById(o.getId()).orElseThrow(), true);
    }

    @Transactional
    public void cancel(String email, String waybillNo, String reason) {
        ShipmentOrder o = editable(senders.current(email), waybillNo);
        move(o, OrderStatus.CANCELLED, user(email), Forms.required(reason, 255, "Reason"));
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
        record(o, o.getStatus(), to, actor, note);
        o.setStatus(to);
    }

    private Saved store(String email, SenderAccount sender, ShipmentOrder o, OrderItem item, boolean send) {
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
        applyFees(o, sender, quote);

        OrderStatus before = isNew ? null : o.getStatus();
        if (send) o.setStatus(OrderStatus.PENDING);
        orders.save(o);
        items.save(item);
        if (!isNew) fees.deleteByOrderId(o.getId());
        if (quote != null) fees.saveAll(feeLines(o, quote));
        if (before != o.getStatus()) record(o, before, o.getStatus(), user(email), null);
        return new Saved(o.getWaybillNo(), problem);
    }

    private ApiException blocked(ApiException e, String email, SenderAccount sender) {
        if (!NO_PRICE_TABLE.equals(e.getCode())) return e;
        events.publishEvent(new PriceTableMissing(email, sender.getCustomer().getId()));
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
    private void applyFees(ShipmentOrder o, SenderAccount sender, QuoteResponse q) {
        boolean priced = q != null;
        o.setPriceTable(priced ? priceTables.getReferenceById(q.priceTable().id()) : null);
        o.setContract(SenderService.hasRunningContract(sender, o.getPickupDate()) ? sender.getContract() : null);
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

    private SenderAccount activeSender(String email) {
        SenderAccount sender = senders.current(email);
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
    private ShipmentOrder editable(SenderAccount sender, String waybillNo) {
        ShipmentOrder o = orders.lockByWaybillNo(waybillNo)
                .filter(x -> x.getCustomer().getId().equals(sender.getCustomer().getId()))
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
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
