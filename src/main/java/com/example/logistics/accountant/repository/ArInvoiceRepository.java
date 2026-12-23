package com.example.logistics.accountant.repository;

import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.enums.InvoiceStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ArInvoiceRepository extends JpaRepository<Invoice, Long> {
    @EntityGraph(attributePaths = {"customer", "contract", "issuedBy"})
    List<Invoice> findAllByOrderByIssueDateDescIdDesc();

    @EntityGraph(attributePaths = {"customer", "contract"})
    List<Invoice> findByCustomerIdAndStatusInOrderByIssueDateAscIdAsc(Long customerId, List<InvoiceStatus> statuses);

    List<Invoice> findByStatusIn(List<InvoiceStatus> statuses);
}

