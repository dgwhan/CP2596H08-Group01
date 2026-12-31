package com.example.logistics.order.repository;

import com.example.logistics.entities.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    List<OrderItem> findByOrderIdOrderById(Long orderId);
    // SND-2 tạo mỗi đơn một dòng hàng hóa
    Optional<OrderItem> findFirstByOrderIdOrderById(Long orderId);
}
