package com.example.logistics.accountant.repository;

import com.example.logistics.entities.InvoiceLine;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ArInvoiceLineRepository extends JpaRepository<InvoiceLine, Long> {
    @EntityGraph(attributePaths = "order")
    List<InvoiceLine> findByInvoiceIdOrderById(Long invoiceId);
}
