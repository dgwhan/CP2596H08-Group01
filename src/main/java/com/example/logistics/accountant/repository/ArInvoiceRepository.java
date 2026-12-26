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
    /** Locks an invoice while recording an adjustment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    java.util.Optional<Invoice> lockInvoice(@Param("id") Long id);

    /** Loads issued invoice totals and sender information for reporting. */
    @EntityGraph(attributePaths = {"customer", "contract"})
    @Query("""
            select i from Invoice i where (:customerId is null or i.customer.id = :customerId)
              and i.issueDate <= :asOf and i.status not in :excluded
            order by i.customer.id, i.issueDate, i.id
            """)
    List<Invoice> reportInvoices(@Param("customerId") Long customerId, @Param("asOf") java.time.LocalDate asOf,
                                 @Param("excluded") List<InvoiceStatus> excluded);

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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> lockById(@Param("id") Long id);

    List<Invoice> findByStatusIn(List<InvoiceStatus> statuses);
}

