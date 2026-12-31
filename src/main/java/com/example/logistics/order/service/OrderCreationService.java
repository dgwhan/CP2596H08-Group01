package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.pricing.dto.QuoteResponse;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** SND-2: tạo đơn, sửa đơn Nháp hoặc Chờ xác nhận, gửi đơn cho KARGO. */
@Service
@RequiredArgsConstructor
public class OrderCreationService {
    static final String NO_PRICE_TABLE = "NO_EFFECTIVE_PRICE_TABLE";

    private final ShipmentOrderRepository orders;
    private final OrderItemRepository items;
    private final UserAccountRepository users;
    private final SenderOrderAccess access;
    private final OrderFeeService feeService;
    private final OrderStatusService statuses;
    private final ApplicationEventPublisher events;

    /** {@code pricingProblem} khác null: đơn Nháp đã lưu nhưng chưa tính được phí. */
    public record Saved(String waybillNo, String pricingProblem) {}

    /** Đơn bị chặn gửi vì không có bảng giá hiệu lực, cần báo Accountant. */
    public record PriceTableMissing(String senderEmail, Long customerId) {}

    /** {@code waybillNo} null là tạo mới. {@code send} false thì giữ nguyên trạng thái Nháp hoặc Chờ xác nhận. */
    @Transactional
    public Saved save(String email, String waybillNo, OrderForm form, boolean send) {
        Customer sender = access.activeSender(email);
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
        feeService.fill(o, item, form);
        return store(email, sender, o, item, send);
    }

    /** Tạo mọi đơn trong form, mỗi đơn một mã vận đơn. Một đơn lỗi thì không đơn nào được tạo. */
    @Transactional
    public List<Saved> saveAll(String email, OrderForm form, boolean send) {
        List<OrderForm> all = form.split();
        List<Saved> saved = new ArrayList<>();
        for (OrderForm one : all) {
            String which = all.size() == 1 ? "" : "Order " + (saved.size() + 1) + ": ";
            try {
                saved.add(save(email, null, one, send));
            } catch (ApiException e) {
                throw new ApiException(e.getCode(), which + e.getMessage(), e.getStatus());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(which + e.getMessage(), e);
            }
        }
        return saved;
    }

    /** Gửi đơn Nháp đã lưu cho KARGO. Phí tính lại theo bảng giá hiện hành. */
    @Transactional
    public void send(String email, String waybillNo) {
        Customer sender = access.activeSender(email);
        ShipmentOrder o = editable(sender, waybillNo);
        if (o.getStatus() != OrderStatus.DRAFT) throw new IllegalStateException("This order was already sent.");
        if (o.getPickupDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("The pickup date has passed. Edit the order and choose a new date.");
        }
        store(email, sender, o, items.findFirstByOrderIdOrderById(o.getId()).orElseThrow(), true);
    }

    private Saved store(String email, Customer sender, ShipmentOrder o, OrderItem item, boolean send) {
        boolean isNew = o.getId() == null;
        // đơn đang Chờ xác nhận mà sửa thì cũng phải tính được phí
        boolean mustPrice = send || o.getStatus() == OrderStatus.PENDING;
        QuoteResponse quote = null;
        String problem = null;
        try {
            quote = feeService.quote(sender, o, item);
        } catch (ApiException e) {
            if (mustPrice || NO_PRICE_TABLE.equals(e.getCode())) throw blocked(e, email, sender);
            problem = e.getMessage();
        }
        o.setContract(sender.hasRunningContract(o.getPickupDate()) ? sender.getContract() : null);
        feeService.applyFees(o, quote);

        OrderStatus before = isNew ? null : o.getStatus();
        if (send) o.setStatus(OrderStatus.PENDING);
        orders.save(o);
        items.save(item);
        feeService.replaceLines(o, quote);
        if (before != o.getStatus()) statuses.record(o, before, o.getStatus(), user(email), null);
        return new Saved(o.getWaybillNo(), problem);
    }

    private ApiException blocked(ApiException e, String email, Customer sender) {
        if (!NO_PRICE_TABLE.equals(e.getCode())) return e;
        events.publishEvent(new PriceTableMissing(email, sender.getId()));
        return new ApiException(e.getCode(), e.getMessage() + " KARGO accounting has been notified.", e.getStatus());
    }

    private ShipmentOrder editable(Customer sender, String waybillNo) {
        ShipmentOrder o = access.own(sender, waybillNo);
        if (!o.getStatus().isEditable()) {
            throw new IllegalStateException("This order is already " + o.getStatus().getLabel().toLowerCase()
                    + ". Only draft and pending orders can be changed here.");
        }
        return o;
    }

    private UserAccount user(String email) {
        return users.findByEmailIgnoreCase(email).orElseThrow();
    }
}
