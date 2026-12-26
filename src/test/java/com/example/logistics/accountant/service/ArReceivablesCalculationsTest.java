package com.example.logistics.accountant.service;

import com.example.logistics.accountant.service.ArReceivablesCalculations.Event;
import com.example.logistics.accountant.service.ArReceivablesCalculations.AgeBucket;
import com.example.logistics.accountant.service.ArReceivablesCalculations.InvoiceHistory;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Kind;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Sender;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArReceivablesCalculationsTest {
    private static final Sender SENDER = new Sender(1L, "C1", "Sender");
    private static final LocalDate AS_OF = LocalDate.of(2026, 12, 31);

    @Test
    void ageRangesAndHistoricalBalancesMatchDetail() {
        assertEquals(AgeBucket.DAYS_0_30, AgeBucket.forDays(30));
        assertEquals(AgeBucket.DAYS_31_60, AgeBucket.forDays(31));
        assertEquals(AgeBucket.DAYS_31_60, AgeBucket.forDays(60));
        assertEquals(AgeBucket.DAYS_61_90, AgeBucket.forDays(61));
        assertEquals(AgeBucket.DAYS_61_90, AgeBucket.forDays(90));
        assertEquals(AgeBucket.OVER_90, AgeBucket.forDays(91));
        var invoice = new InvoiceHistory(1L, SENDER, AS_OF.minusDays(31), new BigDecimal("100"),
                List.of(new Event(AS_OF, Kind.PAYMENT, new BigDecimal("25")),
                        new Event(AS_OF.plusDays(1), Kind.PAYMENT, new BigDecimal("75"))));
        assertEquals(new BigDecimal("75"), ArReceivablesCalculations.balanceAt(invoice, AS_OF));
        assertEquals(new BigDecimal("75"), ArReceivablesCalculations.aging(List.of(invoice), AS_OF)
                .getFirst().days31To60());
    }

    @Test
    void groupsBoundaryAgesAndMatchesOutstandingTotal() {
        List<InvoiceHistory> invoices = new ArrayList<>();
        int[] ages = {30, 31, 60, 61, 90, 91};
        for (int age : ages) {
            invoices.add(new InvoiceHistory((long) age, SENDER, AS_OF.minusDays(age),
                    new BigDecimal("100"), List.of()));
        }
        var row = ArReceivablesCalculations.aging(invoices, AS_OF).getFirst();
        assertEquals(new BigDecimal("100"), row.days0To30());
        assertEquals(new BigDecimal("200"), row.days31To60());
        assertEquals(new BigDecimal("200"), row.days61To90());
        assertEquals(new BigDecimal("100"), row.over90());
        assertEquals(new BigDecimal("600"), row.total());
    }

    @Test
    void closingEqualsNextOpeningWithPaymentsAndAdjustments() {
        var invoice = new InvoiceHistory(1L, SENDER, LocalDate.of(2026, 11, 1), new BigDecimal("100"),
                List.of(new Event(LocalDate.of(2026, 12, 2), Kind.PAYMENT, new BigDecimal("40")),
                        new Event(LocalDate.of(2026, 12, 3), Kind.INCREASE, new BigDecimal("20")),
                        new Event(LocalDate.of(2026, 12, 4), Kind.DECREASE, new BigDecimal("5"))));
        var december = ArReceivablesCalculations.reconcile(List.of(invoice),
                LocalDate.of(2026, 12, 1), AS_OF).getFirst();
        var january = ArReceivablesCalculations.reconcile(List.of(invoice),
                AS_OF.plusDays(1), AS_OF.plusMonths(1)).getFirst();
        assertEquals(new BigDecimal("75"), december.closing());
        assertEquals(december.closing(), january.opening());
        assertEquals(december.closing(), ArReceivablesCalculations.aging(List.of(invoice), AS_OF).getFirst().total());
    }
}
