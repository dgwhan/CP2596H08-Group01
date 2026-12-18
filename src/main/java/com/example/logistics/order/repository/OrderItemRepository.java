package com.example.logistics.order.repository;

import com.example.logistics.entities.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    // SND-2 tạo mỗi đơn một dòng hàng hóa
    Optional<OrderItem> findFirstByOrderIdOrderById(Long orderId);
}
