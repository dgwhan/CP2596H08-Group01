package com.example.logistics.order.repository;

import com.example.logistics.entities.OrderStatusHistory;
import com.example.logistics.entities.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, Long> {
    List<OrderStatusHistory> findByOrderIdOrderByIdDesc(Long orderId);

    Optional<OrderStatusHistory> findFirstByOrderIdAndToStatusOrderByIdDesc(Long orderId, OrderStatus status);

    interface Completion {
        Long getOrderId();
        Instant getCompletedAt();
    }

    @Query("""
            select h.order.id as orderId, max(h.changedAt) as completedAt
            from OrderStatusHistory h
            where h.order.id in :ids and h.toStatus in :statuses
            group by h.order.id
            """)
    List<Completion> findCompletions(@Param("ids") Collection<Long> ids,
                                     @Param("statuses") Collection<OrderStatus> statuses);
}
