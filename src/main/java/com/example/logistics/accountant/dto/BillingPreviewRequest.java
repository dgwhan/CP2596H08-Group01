package com.example.logistics.accountant.dto;

import java.time.LocalDate;

/**
 * Identifies a billing preview and its optional list restrictions.
 *
 * @param customerId customer being billed
 * @param contractId contract being billed
 * @param ref date within the billing period
 * @param query waybill search text
 * @param isPriorOnly whether to show only prior-period orders
 */
public record BillingPreviewRequest(Long customerId, Long contractId, LocalDate ref,
                                    String query, boolean isPriorOnly) {
}
