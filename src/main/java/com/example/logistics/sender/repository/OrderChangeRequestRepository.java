package com.example.logistics.sender.repository;

import com.example.logistics.entities.OrderChangeRequest;
import com.example.logistics.entities.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderChangeRequestRepository extends JpaRepository<OrderChangeRequest, Long> {
    List<OrderChangeRequest> findByOrderIdAndStatusOrderByIdDesc(Long orderId, RequestStatus status);
}
