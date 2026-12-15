package com.example.logistics.sender.repository;

import com.example.logistics.entities.OrderChangeRequest;
import com.example.logistics.entities.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface OrderChangeRequestRepository extends JpaRepository<OrderChangeRequest, Long> {
    boolean existsByOrderIdAndStatus(Long orderId, RequestStatus status);
    List<OrderChangeRequest> findByOrderIdOrderByIdDesc(Long orderId);

    @Query("select r from OrderChangeRequest r join fetch r.order o join fetch o.customer where r.id = :id")
    Optional<OrderChangeRequest> findDetailById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OrderChangeRequest r where r.id = :id")
    Optional<OrderChangeRequest> lockById(@Param("id") Long id);

    List<OrderChangeRequest> findByStatusOrderByIdAsc(RequestStatus status);
}
