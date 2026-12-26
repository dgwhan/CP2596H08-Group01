package com.example.logistics.accountant.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Calculates historical receivables from dated invoice events. */
public final class ArReceivablesCalculations {
    public enum Kind { PAYMENT, INCREASE, DECREASE }

    /** Age ranges measured from the invoice issue date. */
    public enum AgeBucket {
        ALL, DAYS_0_30, DAYS_31_60, DAYS_61_90, OVER_90;

        public static AgeBucket forDays(long days) {
            return days <= 30 ? DAYS_0_30 : days <= 60 ? DAYS_31_60 : days <= 90 ? DAYS_61_90 : OVER_90;
        }

        /** Returns the display label for this range. */
        public String label() {
            return switch (this) {
                case ALL -> "All ages";
                case DAYS_0_30 -> "0–30 days";
                case DAYS_31_60 -> "31–60 days";
                case DAYS_61_90 -> "61–90 days";
                case OVER_90 -> "Over 90 days";
            };
        }
    }

    public record Sender(Long id, String code, String name) {
    }

    public record Event(LocalDate date, Kind kind, BigDecimal amount) {
    }

    public record InvoiceHistory(Long id, String reference, Sender sender, LocalDate issueDate,
                                 BigDecimal total, List<Event> events) {
        public InvoiceHistory(Long id, Sender sender, LocalDate issueDate, BigDecimal total, List<Event> events) {
            this(id, "", sender, issueDate, total, events);
        }
    }

    public record Reconciliation(Sender sender, BigDecimal opening, BigDecimal issued, BigDecimal paid,
                                 BigDecimal increases, BigDecimal decreases, BigDecimal closing) {
    }

    public record Aging(Sender sender, BigDecimal days0To30, BigDecimal days31To60,
                        BigDecimal days61To90, BigDecimal over90, BigDecimal total) {
    }

    private ArReceivablesCalculations() {
    }

    /**
     * Calculates opening and closing balances for each sender.
     *
     * @param invoices invoice histories
     * @param from first day of the period, inclusive
     * @param to last day of the period, inclusive
     * @return sender reconciliation rows
     */
    public static List<Reconciliation> reconcile(List<InvoiceHistory> invoices, LocalDate from, LocalDate to) {
        Map<Sender, Ledger> ledgers = new LinkedHashMap<>();
        for (InvoiceHistory invoice : invoices) {
            if (invoice.issueDate().isAfter(to)) {
                continue;
            }
            Ledger ledger = ledgers.computeIfAbsent(invoice.sender(), sender -> new Ledger());
            if (invoice.issueDate().isBefore(from)) {
                ledger.opening = ledger.opening.add(invoice.total());
            } else {
                ledger.issued = ledger.issued.add(invoice.total());
            }
            for (Event event : invoice.events()) {
                if (event.date().isAfter(to)) {
                    continue;
                }
                if (event.date().isBefore(from)) {
                    ledger.opening = ledger.opening.add(signed(event));
                } else {
                    ledger.add(event);
                }
            }
        }
        return ledgers.entrySet().stream().map(entry -> entry.getValue().row(entry.getKey())).toList();
    }

    /**
     * Groups outstanding invoice balances by age since issue date.
     *
     * @param invoices invoice histories
     * @param asOf inclusive reporting date
     * @return sender aging rows
     */
    public static List<Aging> aging(List<InvoiceHistory> invoices, LocalDate asOf) {
        Map<Sender, BigDecimal[]> buckets = new LinkedHashMap<>();
        for (InvoiceHistory invoice : invoices) {
            if (invoice.issueDate().isAfter(asOf)) {
                continue;
            }
            BigDecimal balance = balanceAt(invoice, asOf);
            if (balance.signum() == 0) {
                continue;
            }
            long days = ChronoUnit.DAYS.between(invoice.issueDate(), asOf);
            int index = AgeBucket.forDays(days).ordinal() - 1;
            BigDecimal[] amounts = buckets.computeIfAbsent(invoice.sender(), sender -> new BigDecimal[]{
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            amounts[index] = amounts[index].add(balance);
        }
        List<Aging> result = new ArrayList<>();
        buckets.forEach((sender, amounts) -> result.add(new Aging(sender, amounts[0], amounts[1], amounts[2],
                amounts[3], amounts[0].add(amounts[1]).add(amounts[2]).add(amounts[3]))));
        return List.copyOf(result);
    }

    /** Returns the outstanding balance at the end of the reporting date. */
    public static BigDecimal balanceAt(InvoiceHistory invoice, LocalDate asOf) {
        if (invoice.issueDate().isAfter(asOf)) {
            return BigDecimal.ZERO;
        }
        return invoice.events().stream().filter(event -> !event.date().isAfter(asOf))
                .map(ArReceivablesCalculations::signed)
                .reduce(invoice.total(), BigDecimal::add).max(BigDecimal.ZERO);
    }

    private static BigDecimal signed(Event event) {
        return event.kind() == Kind.INCREASE ? event.amount() : event.amount().negate();
    }

    private static final class Ledger {
        private BigDecimal opening = BigDecimal.ZERO;
        private BigDecimal issued = BigDecimal.ZERO;
        private BigDecimal paid = BigDecimal.ZERO;
        private BigDecimal increases = BigDecimal.ZERO;
        private BigDecimal decreases = BigDecimal.ZERO;

        private void add(Event event) {
            switch (event.kind()) {
                case PAYMENT -> paid = paid.add(event.amount());
                case INCREASE -> increases = increases.add(event.amount());
                case DECREASE -> decreases = decreases.add(event.amount());
            }
        }

        private Reconciliation row(Sender sender) {
            BigDecimal closing = opening.add(issued).subtract(paid).add(increases).subtract(decreases);
            return new Reconciliation(sender, opening, issued, paid, increases, decreases, closing);
        }
    }
}
