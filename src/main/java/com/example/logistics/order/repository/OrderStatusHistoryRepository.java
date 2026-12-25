package com.example.logistics.order.repository;

import com.example.logistics.entities.OrderStatusHistory;
import com.example.logistics.entities.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, Long> {
    List<OrderStatusHistory> findByOrderIdOrderByIdDesc(Long orderId);

    Optional<OrderStatusHistory> findFirstByOrderIdAndToStatusOrderByIdDesc(Long orderId, OrderStatus status);
}
