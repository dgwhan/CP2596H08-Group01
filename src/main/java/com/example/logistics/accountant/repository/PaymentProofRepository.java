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
