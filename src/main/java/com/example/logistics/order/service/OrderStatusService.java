package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.OrderStatusHistory;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Nơi duy nhất đổi trạng thái đơn và ghi hành trình; gồm cả xác nhận và từ chối của Dispatcher (DSP-3, bước 1). */
@Service
@RequiredArgsConstructor
public class OrderStatusService {
    private final ShipmentOrderRepository orders;
    private final OrderStatusHistoryRepository history;
    private final UserAccountRepository users;
    private final ApplicationEventPublisher events;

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
        if (to == OrderStatus.RETURNING || to == OrderStatus.RETURNED) {
            String email = o.getCustomer() == null ? null : o.getCustomer().getEmail();
            if ((email == null || email.isBlank()) && o.getCustomer() != null) {
                email = users.findFirstByCustomerIdOrderByIdAsc(o.getCustomer().getId())
                        .map(UserAccount::getEmail).orElse(null);
            }
            events.publishEvent(new ReturnStatusChanged(o.getWaybillNo(), email, to));
        }
    }

    /** Ghi một sự kiện vào hành trình mà không đổi trạng thái. */
    public void addNote(ShipmentOrder o, UserAccount actor, String note) {
        record(o, o.getStatus(), o.getStatus(), actor, note);
    }

    /** Bước đầu tiên của đơn mới có {@code from} null. */
    void record(ShipmentOrder o, OrderStatus from, OrderStatus to, UserAccount actor, String note) {
        OrderStatusHistory h = new OrderStatusHistory();
        h.setOrder(o);
        h.setActor(actor);
        h.setFromStatus(from);
        h.setToStatus(to);
        h.setChangedAt(Instant.now());
        h.setNote(note);
        history.save(h);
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
