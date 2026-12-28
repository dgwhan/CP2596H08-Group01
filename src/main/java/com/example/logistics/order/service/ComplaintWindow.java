package com.example.logistics.order.service;

import com.example.logistics.entities.OrderStatusHistory;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Set;

/** Đơn còn khiếu nại được không: đã được KARGO nhận và chưa quá thời hạn sau khi giao. */
@Component
@RequiredArgsConstructor
public class ComplaintWindow {
    // đơn không có hợp đồng: dùng mức mặc định của contract.complaint_deadline_days
    private static final int DEFAULT_DEADLINE_DAYS = 7;
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    // KARGO chưa nhận đơn nên chưa có gì để khiếu nại
    private static final Set<OrderStatus> NOT_ACCEPTED = EnumSet.of(
            OrderStatus.DRAFT, OrderStatus.PENDING, OrderStatus.REJECTED, OrderStatus.CANCELLED);

    private final ShipmentOrderRepository orders;
    private final OrderStatusHistoryRepository orderHistory;

    /** Lý do đơn không khiếu nại được, null là được. */
    @Transactional(readOnly = true)
    public String problem(ShipmentOrder o) {
        if (NOT_ACCEPTED.contains(o.getStatus())) return "KARGO has not accepted this order, so there is nothing to complain about.";
        if (o.getStatus() != OrderStatus.DELIVERED) return null; // chưa giao thì không giới hạn thời gian
        Instant deliveredAt = orderHistory
                .findFirstByOrderIdAndToStatusOrderByIdDesc(o.getId(), OrderStatus.DELIVERED)
                .map(OrderStatusHistory::getChangedAt).orElse(o.getUpdatedAt());
        // đơn truyền vào có thể đã rời session, nên không đọc hợp đồng lazy từ nó
        int days = o.getContract() == null ? DEFAULT_DEADLINE_DAYS : orders.complaintDeadlineDays(o.getId());
        LocalDate deadline = LocalDate.ofInstant(deliveredAt, VN).plusDays(days);
        return LocalDate.now(VN).isAfter(deadline)
                ? "The " + days + "-day complaint period of this order has ended." : null;
    }
}
