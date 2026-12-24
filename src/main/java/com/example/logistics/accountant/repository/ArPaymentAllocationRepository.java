package com.example.logistics.accountant.repository;

import com.example.logistics.entities.PaymentAllocation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ArPaymentAllocationRepository extends JpaRepository<PaymentAllocation, Long> {
    @EntityGraph(attributePaths = "payment")
    List<PaymentAllocation> findByInvoiceIdOrderById(Long invoiceId);
}
