package com.example.logistics.accountant.service;

import com.example.logistics.accountant.exception.ArBillingException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ArPaymentAllocatorTest {
    private final List<ArPaymentAllocator.Balance> balances = List.of(
            balance(3, "2026-02-01", "80"),
            balance(2, "2026-01-01", "100"),
            balance(1, "2026-01-01", "50"));

    @Test
    void appliesPartialPaymentToSelectedInvoice() {
        var plan = ArPaymentAllocator.allocate(balances, 2L, new BigDecimal("40"));
        assertEquals(List.of(new ArPaymentAllocator.Allocation(2L, new BigDecimal("40"))), plan);
    }

    @Test
    void paysSelectedInvoiceInFull() {
        var plan = ArPaymentAllocator.allocate(balances, 2L, new BigDecimal("100"));
        assertEquals(List.of(new ArPaymentAllocator.Allocation(2L, new BigDecimal("100"))), plan);
    }

    @Test
    void distributesAcrossInvoicesByIssueDateThenId() {
        var plan = ArPaymentAllocator.allocate(balances, null, new BigDecimal("170"));
        assertEquals(List.of(
                new ArPaymentAllocator.Allocation(1L, new BigDecimal("50")),
                new ArPaymentAllocator.Allocation(2L, new BigDecimal("100")),
                new ArPaymentAllocator.Allocation(3L, new BigDecimal("20"))), plan);
    }

    @Test
    void rejectsOverpaymentAndUnknownInvoice() {
        assertThrows(ArBillingException.class, () -> ArPaymentAllocator.allocate(balances, null, new BigDecimal("231")));
        assertThrows(ArBillingException.class, () -> ArPaymentAllocator.allocate(balances, 2L, new BigDecimal("101")));
        assertThrows(ArBillingException.class, () -> ArPaymentAllocator.allocate(balances, 9L, BigDecimal.ONE));
    }

    private static ArPaymentAllocator.Balance balance(long id, String date, String amount) {
        return new ArPaymentAllocator.Balance(id, LocalDate.parse(date), new BigDecimal(amount));
    }
}
