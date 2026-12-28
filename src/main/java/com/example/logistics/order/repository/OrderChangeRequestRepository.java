package com.example.logistics.order.repository;

import com.example.logistics.entities.OrderChangeRequest;
import com.example.logistics.entities.enums.RequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderChangeRequestRepository extends JpaRepository<OrderChangeRequest, Long> {
    List<OrderChangeRequest> findByOrderIdOrderByIdDesc(Long orderId);

    boolean existsByOrderIdAndStatus(Long orderId, RequestStatus status);

    @EntityGraph(attributePaths = {"order.customer", "order.deliveryWard.province"})
    Page<OrderChangeRequest> findByStatusOrderById(RequestStatus status, Pageable page);

    /** Đã qua tay Dispatcher; bỏ các thay đổi tự có hiệu lực ngay. */
    @EntityGraph(attributePaths = {"order.customer", "decidedBy"})
    List<OrderChangeRequest> findTop20ByDecidedByNotNullOrderByDecidedAtDesc();

    @Query("select r.order.waybillNo from OrderChangeRequest r where r.id = :id")
    Optional<String> waybillNo(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OrderChangeRequest r where r.id = :id")
    Optional<OrderChangeRequest> lockById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OrderChangeRequest r where r.order.id = :orderId and r.status = :status")
    Optional<OrderChangeRequest> lockByOrder(@Param("orderId") Long orderId, @Param("status") RequestStatus status);

    /** Yêu cầu giao lại còn giá trị: gửi sau lần giao gần nhất. Cũ trước, mới sau. */
    @Query("""
            select r from OrderChangeRequest r where r.order.id in :orderIds and cast(r.requestType as string) = 'REDELIVER'
              and not exists (select 1 from DeliveryAttempt a where a.order = r.order and a.attemptedAt > r.createdAt)
            order by r.id
            """)
    List<OrderChangeRequest> redeliveries(@Param("orderIds") Collection<Long> orderIds);
}
