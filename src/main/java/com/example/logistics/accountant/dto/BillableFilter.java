package com.example.logistics.accountant.dto;

import java.time.LocalDate;

/**
 * Identifies the billing scope and optional order-list filters.
 *
 * @param customerId customer being billed
 * @param contractId contract being billed
 * @param periodFrom first day of the billing period
 * @param periodTo last included day
 * @param query waybill search text, or an empty string
 * @param isPriorOnly whether to show only orders completed before the period
 */
public record BillableFilter(Long customerId, Long contractId, LocalDate periodFrom,
                             LocalDate periodTo, String query, boolean isPriorOnly) {
}
