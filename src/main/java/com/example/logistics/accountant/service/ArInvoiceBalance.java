package com.example.logistics.accountant.service;

import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.enums.InvoiceStatus;

import java.math.BigDecimal;

/** Shared balance and status rules for issued receivables. */
public final class ArInvoiceBalance {
    private ArInvoiceBalance() {
    }

    /**
     * Calculates the unpaid balance including approved adjustments.
     *
     * @param invoice invoice being evaluated
     * @param approvedAdjustmentNet signed total of approved adjustments
     * @return outstanding amount, at least zero
     */
    public static BigDecimal outstanding(Invoice invoice, BigDecimal approvedAdjustmentNet) {
        return invoice.getTotalAmount().add(approvedAdjustmentNet)
                .subtract(invoice.getPaidAmount()).max(BigDecimal.ZERO);
    }

    /**
     * Determines the payment status from the current balance.
     *
     * @param invoice invoice being evaluated
     * @param approvedAdjustmentNet signed total of approved adjustments
     * @return current invoice status
     */
    public static InvoiceStatus status(Invoice invoice, BigDecimal approvedAdjustmentNet) {
        if (outstanding(invoice, approvedAdjustmentNet).signum() == 0) {
            return InvoiceStatus.PAID;
        }
        return invoice.getPaidAmount().signum() > 0
                ? InvoiceStatus.PARTIALLY_PAID : InvoiceStatus.ISSUED;
    }

    /**
     * Refreshes the status after a payment or approved adjustment in the same transaction.
     *
     * @param invoice invoice to update
     * @param approvedAdjustmentNet signed total of approved adjustments
     */
    public static void refreshStatus(Invoice invoice, BigDecimal approvedAdjustmentNet) {
        invoice.setStatus(status(invoice, approvedAdjustmentNet));
    }
}
