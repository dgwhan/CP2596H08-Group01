package com.example.logistics.complaint.repository;

import com.example.logistics.entities.Complaint;
import com.example.logistics.entities.enums.ComplaintStatus;
import com.example.logistics.entities.enums.ComplaintType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {
    boolean existsByOrderIdAndComplaintTypeAndStatus(Long orderId, ComplaintType type, ComplaintStatus status);

    @EntityGraph(attributePaths = "order")
    Page<Complaint> findByOrderCustomerIdOrderByIdDesc(Long customerId, Pageable page);

    @EntityGraph(attributePaths = "order.customer")
    Page<Complaint> findByStatusOrderById(ComplaintStatus status, Pageable page);

    @EntityGraph(attributePaths = "order.customer")
    Page<Complaint> findByStatusNotOrderByIdDesc(ComplaintStatus status, Pageable page);

    // tải sẵn vì open-in-view=false
    @EntityGraph(attributePaths = {"order.customer", "order.priceTable", "order.pickupWard.province", "order.deliveryWard.province"})
    Optional<Complaint> findByComplaintNo(String complaintNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Complaint c where c.complaintNo = :complaintNo")
    Optional<Complaint> lockByComplaintNo(@Param("complaintNo") String complaintNo);

    @Query(value = "select 'CP' || lpad(nextval('complaint_no_seq')::text, 8, '0')", nativeQuery = true)
    String nextComplaintNo();
}
