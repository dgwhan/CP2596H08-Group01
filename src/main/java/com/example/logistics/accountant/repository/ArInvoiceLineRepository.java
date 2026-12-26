package com.example.logistics.accountant.repository;

import com.example.logistics.entities.InvoiceLine;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface ArInvoiceLineRepository extends JpaRepository<InvoiceLine, Long> {
    @EntityGraph(attributePaths = "order")
    List<InvoiceLine> findByInvoiceIdOrderById(Long invoiceId);

    long countByInvoiceId(Long invoiceId);

    boolean existsByInvoiceIdAndOrderId(Long invoiceId, Long orderId);

    @EntityGraph(attributePaths = "order")
    Page<InvoiceLine> findByInvoiceIdAndOrderWaybillNoContainingIgnoreCaseOrderByIdAsc(
            Long invoiceId, String waybill, Pageable pageable);
}
