package com.example.logistics.sender.repository;

import com.example.logistics.entities.ChangeRequest;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ChangeRequestRepository extends JpaRepository<ChangeRequest, Long> {
    List<ChangeRequest> findByCustomerIdOrderByIdDesc(Long customerId);

    Optional<ChangeRequest> findFirstByCustomerIdAndEntityTypeOrderByIdDesc(Long customerId, String type);

    boolean existsByCustomerIdAndStatus(Long customerId, ChangeRequestStatus status);

    boolean existsByCustomerIdAndEntityTypeAndStatus(Long customerId, String type, ChangeRequestStatus status);

    @EntityGraph(attributePaths = "customer")
    List<ChangeRequest> findByEntityTypeAndStatusOrderById(String type, ChangeRequestStatus status);

    @EntityGraph(attributePaths = {"customer", "reviewedBy"})
    List<ChangeRequest> findTop20ByEntityTypeAndStatusNotOrderByReviewedAtDesc(String type, ChangeRequestStatus status);

    // khoá dòng để hai người không duyệt cùng một yêu cầu
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ChangeRequest r where r.id = :id")
    Optional<ChangeRequest> lockById(@Param("id") Long id);
}
