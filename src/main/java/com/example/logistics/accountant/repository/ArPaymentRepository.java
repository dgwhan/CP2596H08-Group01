package com.example.logistics.accountant.repository;

import com.example.logistics.entities.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

/** Stores recorded sender payments. */
public interface ArPaymentRepository extends JpaRepository<Payment, Long> {
    boolean existsByMethodAndReferenceNoIgnoreCase(String method, String referenceNo);
}
