package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.ArInvoiceListItem;
import com.example.logistics.accountant.dto.ArReceivablesListView;
import com.example.logistics.accountant.dto.ArReceivablesSummary;
import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArEligibleOrderRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.entities.AdjustmentNote;
import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Builds receivables lists and calculates outstanding customer balances.
 */
@Service
@RequiredArgsConstructor
public class ArInvoiceService {
    public static final int DUE_SOON_DAYS = 7;

    private final ArInvoiceRepository invoices;
    private final ArAdjustmentNoteRepository adjustments;
    private final ArEligibleOrderRepository eligibleOrders;

    /**
     * Builds the invoice list and its unfiltered summary.
     *
     * @param query customer, contract, or invoice search text
     * @param status optional invoice status
     * @param dueFilter due-date filter
     * @return receivables list and summary
     */
    @Transactional(readOnly = true)
    public ArReceivablesListView listView(String query, InvoiceStatus status, String dueFilter) {
        LocalDate today = LocalDate.now();
        LocalDate dueSoonEnd = today.plusDays(DUE_SOON_DAYS);

        List<Invoice> allInvoices = invoices.findAllByOrderByIssueDateDescIdDesc();
        Map<Long, BigDecimal> adjustmentNetByInvoice = computeAdjustmentNetByInvoice(allInvoices);

        List<ArInvoiceListItem> allItems = allInvoices.stream()
                .map(inv -> toListItem(inv, adjustmentNetByInvoice.getOrDefault(inv.getId(), BigDecimal.ZERO),
                        today, dueSoonEnd))
                .toList();

        List<ArEligibleOrderRepository.UnbilledSenderRow> unbilledSenders =
                eligibleOrders.findUnbilledSenders(List.of(OrderStatus.DELIVERED, OrderStatus.RETURNED),
                        CustomerType.BUSINESS, FeeSettlement.SENDER_PAY);

        ArReceivablesSummary summary = buildSummary(allItems, unbilledSenders);

        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String normalizedDue = dueFilter == null ? "ALL" : dueFilter.trim().toUpperCase(Locale.ROOT);
        List<ArInvoiceListItem> filtered = allItems.stream()
                .filter(item -> matchesQuery(item.invoice(), normalizedQuery))
                .filter(item -> status == null || item.invoice().getStatus() == status)
                .filter(item -> switch (normalizedDue) {
                    case "OVERDUE" -> item.overdue();
                    case "DUE_SOON" -> item.dueSoon();
                    default -> true;
                })
                .toList();

        return new ArReceivablesListView(
                summary,
                filtered,
                !allItems.isEmpty(),
                unbilledSenders,
                List.of()
        );
    }

    private static boolean matchesQuery(Invoice invoice, String q) {
        if (q.isEmpty()) return true;
        return contains(invoice.getInvoiceNo(), q)
                || contains(invoice.getCustomer().getName(), q)
                || contains(invoice.getCustomer().getCode(), q)
                || contains(invoice.getContract().getContractNo(), q);
    }

    private static boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }

    /**
     * Checks whether a customer has outstanding invoices or unbilled orders.
     *
     * @param customerId customer ID
     * @return whether the customer has outstanding debt
     */
    @Transactional(readOnly = true)
    public boolean hasOutstandingDebt(Long customerId) {
        return getCustomerOutstandingBalance(customerId).signum() > 0
                || eligibleOrders.countUnbilled(customerId, List.of(OrderStatus.DELIVERED, OrderStatus.RETURNED),
                        CustomerType.BUSINESS, FeeSettlement.SENDER_PAY) > 0;
    }

    /**
     * Calculates the outstanding balance after approved adjustments and payments.
     *
     * @param customerId customer ID
     * @return outstanding balance
     */
    @Transactional(readOnly = true)
    public BigDecimal getCustomerOutstandingBalance(Long customerId) {
        List<Invoice> invoiceList = invoices.findByCustomerIdAndStatusInOrderByIssueDateAscIdAsc(
                customerId, List.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.PAID));
        if (invoiceList.isEmpty()) {
            return BigDecimal.ZERO;
        }
        Map<Long, BigDecimal> adjMap = computeAdjustmentNetByInvoice(invoiceList);
        return invoiceList.stream()
                .map(inv -> ArInvoiceBalance.outstanding(inv, adjMap.getOrDefault(inv.getId(), BigDecimal.ZERO)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Issued invoices of one customer, newest first. Drafts and voided invoices are left out. */
    @Transactional(readOnly = true)
    public List<ArInvoiceListItem> customerInvoices(Long customerId) {
        List<Invoice> list = invoices.findByCustomerIdAndStatusInOrderByIssueDateAscIdAsc(customerId, List.of(
                InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.PAID, InvoiceStatus.OVERDUE)).reversed();
        Map<Long, BigDecimal> nets = computeAdjustmentNetByInvoice(list);
        LocalDate today = LocalDate.now();
        return list.stream().map(i -> toListItem(i, nets.getOrDefault(i.getId(), BigDecimal.ZERO),
                today, today.plusDays(DUE_SOON_DAYS))).toList();
    }

    private Map<Long, BigDecimal> computeAdjustmentNetByInvoice(List<Invoice> invoiceList) {
        if (invoiceList.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = invoiceList.stream().map(Invoice::getId).toList();
        return adjustments.findByInvoiceIdInAndStatus(ids, RequestStatus.APPROVED).stream()
                .collect(Collectors.groupingBy(
                        note -> note.getInvoice().getId(),
                        Collectors.reducing(BigDecimal.ZERO, ArInvoiceService::signedAmount, BigDecimal::add)));
    }

    private static BigDecimal signedAmount(AdjustmentNote note) {
        return note.getDirection() == AdjustmentDirection.DECREASE
                ? note.getAmount().negate()
                : note.getAmount();
    }

    private static ArInvoiceListItem toListItem(
            Invoice invoice, BigDecimal adjNet, LocalDate today, LocalDate dueSoonEnd) {
        BigDecimal effectiveTotal = invoice.getTotalAmount().add(adjNet);
        BigDecimal balance = ArInvoiceBalance.outstanding(invoice, adjNet);
        boolean open = balance.signum() > 0;
        boolean overdue = open && invoice.getDueDate().isBefore(today);
        boolean dueSoon = open && !invoice.getDueDate().isBefore(today) && !invoice.getDueDate().isAfter(dueSoonEnd);
        return new ArInvoiceListItem(invoice, adjNet, effectiveTotal, balance, overdue, dueSoon);
    }

    private static ArReceivablesSummary buildSummary(
            List<ArInvoiceListItem> allItems,
            List<ArEligibleOrderRepository.UnbilledSenderRow> unbilledSenders) {
        BigDecimal totalOutstanding = allItems.stream()
                .map(ArInvoiceListItem::balance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overdueAmount = allItems.stream()
                .filter(ArInvoiceListItem::overdue)
                .map(ArInvoiceListItem::balance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long overdueCount = allItems.stream().filter(ArInvoiceListItem::overdue).count();
        long dueSoonCount = allItems.stream().filter(ArInvoiceListItem::dueSoon).count();
        long unbilledOrderCount = unbilledSenders.stream()
                .mapToLong(ArEligibleOrderRepository.UnbilledSenderRow::getOrderCount)
                .sum();
        BigDecimal unbilledAmount = unbilledSenders.stream()
                .map(ArEligibleOrderRepository.UnbilledSenderRow::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ArReceivablesSummary(
                totalOutstanding, overdueAmount, overdueCount, dueSoonCount, unbilledOrderCount, unbilledAmount);
    }
}
