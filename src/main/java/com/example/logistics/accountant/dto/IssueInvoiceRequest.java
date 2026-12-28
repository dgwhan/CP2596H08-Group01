package com.example.logistics.accountant.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Identifies the invoice scope and the total confirmed by the accountant.
 *
 * @param customerId customer being billed
 * @param contractId contract being billed
 * @param ref date within the billing period
 * @param expectedTotal total shown in the preview
 */
public record IssueInvoiceRequest(Long customerId, Long contractId,
                                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ref,
                                  BigDecimal expectedTotal) {
}
