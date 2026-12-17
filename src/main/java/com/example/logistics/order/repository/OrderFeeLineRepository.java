package com.example.logistics.order.repository;

import com.example.logistics.entities.OrderFeeLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderFeeLineRepository extends JpaRepository<OrderFeeLine, Long> {
    List<OrderFeeLine> findByOrderIdOrderById(Long orderId);

    void deleteByOrderId(Long orderId);
}
