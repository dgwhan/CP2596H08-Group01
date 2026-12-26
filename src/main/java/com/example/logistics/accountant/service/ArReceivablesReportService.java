package com.example.logistics.accountant.service;

import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArAgingDetailRepository;
import com.example.logistics.accountant.repository.ArCustomerRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.accountant.repository.ArPaymentAllocationRepository;
import com.example.logistics.entities.AdjustmentNote;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.PaymentAllocation;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.example.logistics.accountant.service.ArReceivablesCalculations.Aging;
import com.example.logistics.accountant.service.ArReceivablesCalculations.AgeBucket;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Event;
import com.example.logistics.accountant.service.ArReceivablesCalculations.InvoiceHistory;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Kind;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Reconciliation;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Sender;

/** Loads invoice events for reconciliation and aging reports. */
@Service
@RequiredArgsConstructor
public class ArReceivablesReportService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final ArInvoiceRepository invoices;
    private final ArPaymentAllocationRepository payments;
    private final ArAdjustmentNoteRepository adjustments;
    private final ArCustomerRepository customers;
    private final ArAgingDetailRepository agingDetails;

    public record StatementLine(LocalDate date, Long invoiceId, String reference, String description,
                                BigDecimal debit, BigDecimal credit,
                                BigDecimal balance) {
    }

    public record Statement(Sender sender, LocalDate from, LocalDate to, Reconciliation summary,
                            List<StatementLine> lines) {
    }

    public record AgingLine(Long invoiceId, String reference, LocalDate issueDate, long days,
                            AgeBucket bucket, BigDecimal balance) {
    }

    public record BucketBreakdown(AgeBucket bucket, BigDecimal amount, long count, BigDecimal percent) {
    }

    public record AgingDetail(Sender sender, LocalDate asOf, AgeBucket bucket, Page<AgingLine> page,
                              BigDecimal total, long invoiceCount, List<BucketBreakdown> breakdown) {
    }

    private record Entry(LocalDate date, int priority, Long id, Long invoiceId, String reference,
                         String description, BigDecimal debit, BigDecimal credit) {
    }

    /**
     * Builds a running ledger for exactly one sender.
     *
     * @param customerId sender ID
     * @param from first day, inclusive
     * @param to last day, inclusive
     * @return statement and chronological ledger entries
     */
    @Transactional(readOnly = true)
    public Statement statement(Long customerId, LocalDate from, LocalDate to) {
        if (customerId == null || from == null || to == null || from.isAfter(to)) {
            throw new ArBillingException("Select a sender and a valid date range.");
        }
        Customer customer = customers.findById(customerId)
                .filter(sender -> sender.getCustomerType() == CustomerType.BUSINESS)
                .orElseThrow(() -> new ArBillingException("Sender not found."));
        Sender sender = new Sender(customer.getId(), customer.getCode(), customer.getName());
        List<Invoice> candidates = invoices.reportInvoices(customerId, to, List.of(
                InvoiceStatus.DRAFT, InvoiceStatus.VOID));
        if (candidates.isEmpty()) {
            var zero = BigDecimal.ZERO;
            return new Statement(sender, from, to, new Reconciliation(sender, zero, zero, zero, zero, zero, zero),
                    List.of());
        }
        return statement(sender, from, to, candidates);
    }

    private Statement statement(Sender sender, LocalDate from, LocalDate to, List<Invoice> candidates) {
        List<Long> ids = candidates.stream().map(Invoice::getId).toList();
        List<Entry> entries = new ArrayList<>();
        Map<Long, List<Event>> events = new HashMap<>();
        for (Invoice invoice : candidates) {
            entries.add(new Entry(invoice.getIssueDate(), 0, invoice.getId(), invoice.getId(),
                    invoice.getInvoiceNo(), "Invoice issued", invoice.getTotalAmount(), BigDecimal.ZERO));
        }
        payments.findByInvoiceIdIn(ids).forEach(payment -> {
            addPayment(events, payment);
            Invoice invoice = payment.getInvoice();
            LocalDate date = payment.getPayment().getPaidAt().atZone(ZONE).toLocalDate();
            String reference = payment.getPayment().getReferenceNo();
            String description = reference == null || reference.isBlank() ? "Payment" : "Payment · " + reference;
            entries.add(new Entry(date, 1, payment.getId(), invoice.getId(), invoice.getInvoiceNo(), description,
                    BigDecimal.ZERO, payment.getAmount()));
        });
        adjustments.findByInvoiceIdInAndStatus(ids, RequestStatus.APPROVED).forEach(note -> {
            addAdjustment(events, note);
            Invoice invoice = note.getInvoice();
            LocalDate date = note.getCreatedAt().atZone(ZONE).toLocalDate();
            boolean increase = note.getDirection() == AdjustmentDirection.INCREASE;
            entries.add(new Entry(date, 2, note.getId(), invoice.getId(), invoice.getInvoiceNo(),
                    (increase ? "Increase · " : "Decrease · ") + note.getReason(),
                    increase ? note.getAmount() : BigDecimal.ZERO,
                    increase ? BigDecimal.ZERO : note.getAmount()));
        });
        List<InvoiceHistory> histories = candidates.stream().map(invoice -> history(invoice, events)).toList();
        Reconciliation summary = ArReceivablesCalculations.reconcile(histories, from, to).getFirst();
        List<StatementLine> lines = runningLines(entries, from, to, summary.opening());
        return new Statement(sender, from, to, summary, lines);
    }

    private static List<StatementLine> runningLines(List<Entry> entries, LocalDate from, LocalDate to,
                                                    BigDecimal opening) {
        List<StatementLine> lines = new ArrayList<>();
        BigDecimal balance = opening;
        var sorted = entries.stream().filter(entry -> !entry.date().isBefore(from) && !entry.date().isAfter(to))
                .sorted(Comparator.comparing(Entry::date).thenComparingInt(Entry::priority).thenComparing(Entry::id))
                .toList();
        for (Entry entry : sorted) {
            balance = balance.add(entry.debit()).subtract(entry.credit());
            lines.add(new StatementLine(entry.date(), entry.invoiceId(), entry.reference(), entry.description(),
                    entry.debit(), entry.credit(), balance));
        }
        return List.copyOf(lines);
    }

    /**
     * Builds a sender reconciliation for an inclusive date range.
     *
     * @param customerId optional sender ID
     * @param from first day
     * @param to last day
     * @return reconciliation rows
     */
    @Transactional(readOnly = true)
    public List<Reconciliation> reconcile(Long customerId, LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new ArBillingException("Enter a valid date range.");
        }
        return ArReceivablesCalculations.reconcile(histories(customerId, to), from, to);
    }

    /**
     * Builds an aging report as of the selected date.
     *
     * @param customerId optional sender ID
     * @param asOf inclusive reporting date
     * @return sender aging rows
     */
    @Transactional(readOnly = true)
    public List<Aging> aging(Long customerId, LocalDate asOf) {
        if (asOf == null) {
            throw new ArBillingException("Enter a reporting date.");
        }
        return ArReceivablesCalculations.aging(histories(customerId, asOf), asOf);
    }

    /**
     * Lists the outstanding invoices behind one sender's aging balance.
     *
     * @param customerId sender ID
     * @param asOf inclusive reporting date
     * @param bucket age range, or ALL
     * @param query optional invoice number search
     * @param page zero-based page number
     * @param size page size, 20 or 50
     * @return matching historical invoice balances and unfiltered breakdown
     */
    @Transactional(readOnly = true)
    public AgingDetail agingDetail(Long customerId, LocalDate asOf, AgeBucket bucket, String query, int page, int size) {
        if (customerId == null || asOf == null || bucket == null) {
            throw new ArBillingException("Select a sender, reporting date and age range.");
        }
        Customer customer = customers.findById(customerId)
                .filter(sender -> sender.getCustomerType() == CustomerType.BUSINESS)
                .orElseThrow(() -> new ArBillingException("Sender not found."));
        Sender sender = new Sender(customer.getId(), customer.getCode(), customer.getName());
        String term = query == null ? "" : query.strip();
        if (term.length() > 100) {
            term = term.substring(0, 100);
        }
        var totals = agingDetails.totals(customerId, asOf, "");
        BigDecimal total = totals.stream().map(ArAgingDetailRepository.BucketTotal::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long count = totals.stream().mapToLong(ArAgingDetailRepository.BucketTotal::getCount).sum();
        List<BucketBreakdown> breakdown = new ArrayList<>();
        for (AgeBucket age : AgeBucket.values()) {
            if (age == AgeBucket.ALL) {
                continue;
            }
            var row = totals.stream().filter(item -> item.getBucket() == age.ordinal()).findFirst();
            BigDecimal amount = row.map(ArAgingDetailRepository.BucketTotal::getAmount).orElse(BigDecimal.ZERO);
            long items = row.map(ArAgingDetailRepository.BucketTotal::getCount).orElse(0L);
            BigDecimal percent = total.signum() == 0 ? BigDecimal.ZERO : amount.multiply(BigDecimal.valueOf(100))
                    .divide(total, 6, RoundingMode.HALF_UP);
            breakdown.add(new BucketBreakdown(age, amount, items, percent));
        }
        var filtered = term.isEmpty() ? totals : agingDetails.totals(customerId, asOf, term);
        long matches = filtered.stream().filter(row -> bucket == AgeBucket.ALL || row.getBucket() == bucket.ordinal())
                .mapToLong(ArAgingDetailRepository.BucketTotal::getCount).sum();
        int pageSize = size == 50 ? 50 : 20;
        int lastPage = matches == 0 ? 0 : (int) ((matches - 1) / pageSize);
        var request = PageRequest.of(Math.min(Math.max(page, 0), lastPage), pageSize);
        List<AgingLine> lines = agingDetails.page(customerId, asOf, term, bucket.ordinal(), request).stream()
                .map(row -> new AgingLine(row.getId(), row.getReference(), row.getIssueDate(), row.getAge(),
                        AgeBucket.values()[row.getBucket()], row.getBalance())).toList();
        return new AgingDetail(sender, asOf, bucket, new PageImpl<>(lines, request, matches), total, count,
                List.copyOf(breakdown));
    }

    private List<InvoiceHistory> histories(Long customerId, LocalDate asOf) {
        List<Invoice> candidates = invoices.reportInvoices(customerId, asOf, List.of(
                InvoiceStatus.DRAFT, InvoiceStatus.VOID));
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<Long> ids = candidates.stream().map(Invoice::getId).toList();
        Map<Long, List<Event>> events = new HashMap<>();
        payments.findByInvoiceIdIn(ids).forEach(payment -> addPayment(events, payment));
        adjustments.findByInvoiceIdInAndStatus(ids, RequestStatus.APPROVED)
                .forEach(note -> addAdjustment(events, note));
        return candidates.stream().map(invoice -> history(invoice, events)).toList();
    }

    private static void addPayment(Map<Long, List<Event>> events, PaymentAllocation allocation) {
        LocalDate date = allocation.getPayment().getPaidAt().atZone(ZONE).toLocalDate();
        events.computeIfAbsent(allocation.getInvoice().getId(), id -> new ArrayList<>())
                .add(new Event(date, Kind.PAYMENT, allocation.getAmount()));
    }

    private static void addAdjustment(Map<Long, List<Event>> events, AdjustmentNote note) {
        LocalDate date = note.getCreatedAt().atZone(ZONE).toLocalDate();
        Kind kind = note.getDirection() == AdjustmentDirection.INCREASE ? Kind.INCREASE : Kind.DECREASE;
        events.computeIfAbsent(note.getInvoice().getId(), id -> new ArrayList<>())
                .add(new Event(date, kind, note.getAmount()));
    }

    private static InvoiceHistory history(Invoice invoice, Map<Long, List<Event>> events) {
        var customer = invoice.getCustomer();
        Sender sender = new Sender(customer.getId(), customer.getCode(), customer.getName());
        return new InvoiceHistory(invoice.getId(), invoice.getInvoiceNo(), sender, invoice.getIssueDate(), invoice.getTotalAmount(),
                events.getOrDefault(invoice.getId(), List.of()));
    }
}
