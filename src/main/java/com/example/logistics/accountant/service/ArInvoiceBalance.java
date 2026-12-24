package com.example.logistics.accountant.service;

import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.enums.InvoiceStatus;

import java.math.BigDecimal;

/** Shared balance and status rules for issued receivables. */
public final class ArInvoiceBalance {
    private ArInvoiceBalance() {}

    public static BigDecimal outstanding(Invoice invoice, BigDecimal approvedAdjustmentNet) {
        return invoice.getTotalAmount().add(approvedAdjustmentNet)
                .subtract(invoice.getPaidAmount()).max(BigDecimal.ZERO);
    }

    public static InvoiceStatus status(Invoice invoice, BigDecimal approvedAdjustmentNet) {
        if (outstanding(invoice, approvedAdjustmentNet).signum() == 0) return InvoiceStatus.PAID;
        return invoice.getPaidAmount().signum() > 0
                ? InvoiceStatus.PARTIALLY_PAID : InvoiceStatus.ISSUED;
    }

    /** Call after changing a payment or approving an adjustment in the same transaction. */
    public static void refreshStatus(Invoice invoice, BigDecimal approvedAdjustmentNet) {
        invoice.setStatus(status(invoice, approvedAdjustmentNet));
    }
}
