package com.example.logistics.accountant.service;

import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.enums.InvoiceStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArInvoiceBalanceTest {
    @Test
    void paidInvoiceBecomesPartiallyPaidAfterIncrease() {
        Invoice invoice = new Invoice();
        invoice.setTotalAmount(new BigDecimal("100"));
        invoice.setPaidAmount(new BigDecimal("100"));
        invoice.setStatus(InvoiceStatus.PAID);

        ArInvoiceBalance.refreshStatus(invoice, new BigDecimal("25"));

        assertEquals(InvoiceStatus.PARTIALLY_PAID, invoice.getStatus());
        assertEquals(0, new BigDecimal("25").compareTo(ArInvoiceBalance.outstanding(invoice, new BigDecimal("25"))));
        assertEquals(0, new BigDecimal("100").compareTo(invoice.getTotalAmount()));
    }

    @Test
    void statusReflectsOutstandingAndPayments() {
        Invoice invoice = new Invoice();
        invoice.setTotalAmount(new BigDecimal("100"));
        invoice.setPaidAmount(BigDecimal.ZERO);
        assertEquals(InvoiceStatus.ISSUED, ArInvoiceBalance.status(invoice, BigDecimal.ZERO));
        invoice.setPaidAmount(new BigDecimal("40"));
        assertEquals(InvoiceStatus.PARTIALLY_PAID, ArInvoiceBalance.status(invoice, BigDecimal.ZERO));
        invoice.setPaidAmount(new BigDecimal("100"));
        assertEquals(InvoiceStatus.PAID, ArInvoiceBalance.status(invoice, BigDecimal.ZERO));
    }
}
