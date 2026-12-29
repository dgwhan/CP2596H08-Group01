package com.example.logistics.sender.repository;

import com.example.logistics.entities.OrderChangeRequest;
import com.example.logistics.entities.enums.RequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository("senderOrderChangeRequestRepository")
public interface OrderChangeRequestRepository extends JpaRepository<OrderChangeRequest, Long> {
    List<OrderChangeRequest> findByOrderIdAndStatusOrderByIdDesc(Long orderId, RequestStatus status);

    boolean existsByOrderIdAndStatus(Long orderId, RequestStatus status);

    List<OrderChangeRequest> findByOrderIdOrderByIdDesc(Long orderId);

    List<OrderChangeRequest> findByStatusOrderByIdAsc(RequestStatus status);

    @Query("select r from OrderChangeRequest r join fetch r.order o join fetch o.customer where r.id = :id")
    Optional<OrderChangeRequest> findDetailById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OrderChangeRequest r where r.id = :id")
    Optional<OrderChangeRequest> lockById(@Param("id") Long id);
}
