package com.example.logistics.accountant.repository;

import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.enums.InvoiceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ArInvoiceRepository extends JpaRepository<Invoice, Long> {
    @EntityGraph(attributePaths = {"customer", "contract", "issuedBy"})
    List<Invoice> findAllByOrderByIssueDateDescIdDesc();

    @EntityGraph(attributePaths = {"customer", "contract"})
    List<Invoice> findByCustomerIdAndStatusInOrderByIssueDateAscIdAsc(Long customerId, List<InvoiceStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> lockById(@Param("id") Long id);

    List<Invoice> findByStatusIn(List<InvoiceStatus> statuses);
}

