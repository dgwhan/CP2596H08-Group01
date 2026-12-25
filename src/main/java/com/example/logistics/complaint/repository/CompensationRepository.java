package com.example.logistics.complaint.repository;

import com.example.logistics.entities.Compensation;
import com.example.logistics.entities.enums.CompensationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CompensationRepository extends JpaRepository<Compensation, Long> {
    Optional<Compensation> findByComplaintId(Long complaintId);

    @EntityGraph(attributePaths = "complaint.order.customer")
    List<Compensation> findByStatusOrderById(CompensationStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Compensation c where c.id = :id")
    Optional<Compensation> lockById(@Param("id") Long id);
}
