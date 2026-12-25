package com.example.logistics.accountant.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Captures a sender payment and an optional invoice selection.
 *
 * @param customerId sender receiving the payment credit
 * @param invoiceId selected invoice, or null for FIFO allocation
 * @param amount amount received
 * @param paidDate date received
 * @param method payment method
 * @param referenceNo payment document reference
 * @param documentUrl optional document location
 */
public record RecordPaymentRequest(Long customerId, Long invoiceId, BigDecimal amount,
                                   @org.springframework.format.annotation.DateTimeFormat(pattern = "dd/MM/yyyy")
                                   LocalDate paidDate, String method, String referenceNo, String documentUrl) {
}
