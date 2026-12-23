package com.example.logistics.accountant.dto;

import com.example.logistics.entities.Invoice;

import java.math.BigDecimal;

public record ArInvoiceListItem(
        Invoice invoice,
        BigDecimal adjustmentNet,
        BigDecimal effectiveTotal,
        BigDecimal balance,
        boolean overdue,
        boolean dueSoon
) {
}

