package com.example.logistics.accountant.repository;

import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.enums.InvoiceStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;

public interface ArInvoiceRepository extends JpaRepository<Invoice, Long> {
    /** Locks candidate invoices in FIFO order for payment allocation. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select i from Invoice i where i.customer.id = :customerId and i.status in :statuses
            order by i.issueDate asc, i.id asc
            """)
    List<Invoice> lockForPayment(@Param("customerId") Long customerId,
                                 @Param("statuses") List<InvoiceStatus> statuses);

    @EntityGraph(attributePaths = {"customer", "contract", "issuedBy"})
    List<Invoice> findAllByOrderByIssueDateDescIdDesc();

    @EntityGraph(attributePaths = {"customer", "contract"})
    List<Invoice> findByCustomerIdAndStatusInOrderByIssueDateAscIdAsc(Long customerId, List<InvoiceStatus> statuses);

    List<Invoice> findByStatusIn(List<InvoiceStatus> statuses);
}

