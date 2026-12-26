package com.example.logistics.accountant.service;

import com.example.logistics.accountant.exception.ArBillingException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Plans allocations against outstanding invoices in issue-date and ID order. */
final class ArPaymentAllocator {
    record Balance(Long invoiceId, LocalDate issueDate, BigDecimal outstanding) {
    }

    record Allocation(Long invoiceId, BigDecimal amount) {
    }

    private ArPaymentAllocator() {
    }

    static List<Allocation> allocate(List<Balance> balances, Long invoiceId, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new ArBillingException("Payment amount must be greater than zero.");
        }
        List<Balance> eligible = balances.stream()
                .filter(balance -> balance.outstanding().signum() > 0)
                .filter(balance -> invoiceId == null || Objects.equals(balance.invoiceId(), invoiceId))
                .sorted(Comparator.comparing(Balance::issueDate).thenComparing(Balance::invoiceId))
                .toList();
        BigDecimal total = eligible.stream().map(Balance::outstanding).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.compareTo(total) > 0) {
            throw new ArBillingException(invoiceId == null
                    ? "Payment exceeds the sender's invoiced outstanding balance."
                    : "Payment exceeds the selected invoice's outstanding balance.");
        }
        List<Allocation> allocations = new ArrayList<>();
        BigDecimal remaining = amount;
        for (Balance balance : eligible) {
            if (remaining.signum() == 0) {
                break;
            }
            BigDecimal applied = remaining.min(balance.outstanding());
            allocations.add(new Allocation(balance.invoiceId(), applied));
            remaining = remaining.subtract(applied);
        }
        return List.copyOf(allocations);
    }
}
