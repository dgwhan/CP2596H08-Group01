package com.example.logistics.complaint.repository;

import com.example.logistics.entities.Compensation;
import com.example.logistics.entities.enums.CompensationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CompensationRepository extends JpaRepository<Compensation, Long> {
    // tải sẵn vì open-in-view=false
    @EntityGraph(attributePaths = {"invoice", "statement"})
    Optional<Compensation> findByComplaintId(Long complaintId);

    List<Compensation> findByComplaintIdIn(Collection<Long> complaintIds);

    List<Compensation> findByStatementId(Long statementId);

    @Query("""
            select c from Compensation c join fetch c.complaint complaint join fetch complaint.order o
            where o.customer.id = :customerId and c.status = :status
              and c.statement is null and c.invoice is null
            order by c.id
            """)
    List<Compensation> findAvailableForStatement(@Param("customerId") Long customerId,
                                                  @Param("status") CompensationStatus status);

    @EntityGraph(attributePaths = {"complaint.order.customer", "invoice", "statement"})
    List<Compensation> findByStatusOrderById(CompensationStatus status);

    @EntityGraph(attributePaths = {"complaint.order.customer", "approvedBy", "invoice", "statement"})
    @Query("select c from Compensation c where c.id = :id")
    Optional<Compensation> findDetail(@Param("id") Long id);

    @EntityGraph(attributePaths = "complaint")
    List<Compensation> findByInvoiceId(Long invoiceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Compensation c where c.id = :id")
    Optional<Compensation> lockById(@Param("id") Long id);
}
