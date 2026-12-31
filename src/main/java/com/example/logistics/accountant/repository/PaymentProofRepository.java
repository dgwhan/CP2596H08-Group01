package com.example.logistics.accountant.repository;

import com.example.logistics.entities.PaymentProof;
import com.example.logistics.entities.enums.RequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PaymentProofRepository extends JpaRepository<PaymentProof, Long> {
    boolean existsByBankReferenceIgnoreCase(String bankReference);

    long countByStatus(RequestStatus status);

    @EntityGraph(attributePaths = {"invoice.customer", "reviewedBy"})
    @Query("select p from PaymentProof p where p.id = :id")
    Optional<PaymentProof> findDetail(@Param("id") Long id);

    @EntityGraph(attributePaths = {"invoice.customer", "reviewedBy"})
    @Query("""
            select p from PaymentProof p
            where p.status = :status
              and (lower(p.invoice.invoiceNo) like concat('%', :query, '%')
                or lower(p.invoice.customer.name) like concat('%', :query, '%')
                or lower(p.invoice.customer.code) like concat('%', :query, '%'))
            order by p.createdAt desc, p.id desc
            """)
    org.springframework.data.domain.Page<PaymentProof> search(@Param("status") RequestStatus status,
            @Param("query") String query, org.springframework.data.domain.Pageable pageable);
    boolean existsByInvoiceIdAndStatus(Long invoiceId, RequestStatus status);

    List<PaymentProof> findByInvoiceIdOrderByIdDesc(Long invoiceId);

    List<PaymentProof> findByInvoiceCustomerIdAndStatus(Long customerId, RequestStatus status);

    @EntityGraph(attributePaths = "invoice.customer")
    List<PaymentProof> findByStatusOrderById(RequestStatus status);

    @EntityGraph(attributePaths = {"invoice.customer", "reviewedBy"})
    List<PaymentProof> findTop20ByStatusNotOrderByUpdatedAtDesc(RequestStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentProof p where p.id = :id")
    Optional<PaymentProof> lockById(@Param("id") Long id);

    @Query("select p.invoice.customer.id from PaymentProof p where p.id = :id")
    Long customerId(@Param("id") Long id);
}
