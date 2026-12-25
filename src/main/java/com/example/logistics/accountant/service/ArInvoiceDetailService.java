package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArInvoiceLineRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.accountant.repository.ArPaymentAllocationRepository;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * Loads invoice summaries, payments, adjustments, and paged order lines.
 */
@Service
@RequiredArgsConstructor
public class ArInvoiceDetailService {
    private final ArInvoiceRepository invoices;
    private final ArInvoiceLineRepository lines;
    private final ArPaymentAllocationRepository payments;
    private final ArAdjustmentNoteRepository adjustments;

    public record Line(String waybill, BigDecimal fee, BigDecimal surcharge, BigDecimal discount, BigDecimal total) {}
    public record Payment(LocalDate date, String method, String reference, BigDecimal amount) {}
    public record Adjustment(String direction, String reason, String status, BigDecimal amount) {}
    public record Detail(String invoiceNo, String customer, String contract, LocalDate periodFrom, LocalDate periodTo,
                         LocalDate issueDate, LocalDate dueDate, InvoiceStatus status, BigDecimal originalTotal,
                         BigDecimal adjustmentNet, BigDecimal effectiveTotal, BigDecimal paid, BigDecimal balance,
                         long lineCount, List<Payment> payments, List<Adjustment> adjustments) {}

    /**
     * Finds invoice lines matching a waybill search.
     *
     * @param invoiceId invoice ID
     * @param query waybill search text
     * @param pageable requested page
     * @return matching invoice lines
     */
    @Transactional(readOnly = true)
    public Page<Line> orderLines(Long invoiceId, String query, Pageable pageable) {
        return lines.findByInvoiceIdAndOrderWaybillNoContainingIgnoreCaseOrderByIdAsc(invoiceId, query, pageable)
                .map(l -> new Line(l.getOrder().getWaybillNo(), l.getFeeAmount(), l.getSurchargeAmount(),
                        l.getDiscountAmount(), l.getLineTotal()));
    }

    /**
     * Loads the invoice summary without loading its order lines.
     *
     * @param id invoice ID
     * @return invoice details when the invoice exists
     */
    @Transactional(readOnly = true)
    public Optional<Detail> find(Long id) {
        return invoices.findById(id).map(invoice -> {
            var notes = adjustments.findByInvoiceIdOrderByCreatedAtAscIdAsc(id);
            BigDecimal net = notes.stream().filter(n -> n.getStatus() == RequestStatus.APPROVED)
                    .map(n -> n.getDirection() == AdjustmentDirection.DECREASE ? n.getAmount().negate() : n.getAmount())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new Detail(invoice.getInvoiceNo(), invoice.getCustomer().getName(),
                    invoice.getContract().getContractNo(),
                    invoice.getPeriodFrom(), invoice.getPeriodTo(), invoice.getIssueDate(), invoice.getDueDate(),
                    invoice.getStatus(), invoice.getTotalAmount(), net, invoice.getTotalAmount().add(net),
                    invoice.getPaidAmount(), ArInvoiceBalance.outstanding(invoice, net),
                    lines.countByInvoiceId(id),
                    payments.findByInvoiceIdOrderById(id).stream().map(p -> new Payment(
                            p.getPayment().getPaidAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate(),
                            p.getPayment().getMethod(), p.getPayment().getReferenceNo(), p.getAmount())).toList(),
                    notes.stream().map(n -> new Adjustment(n.getDirection().name(), n.getReason(),
                            n.getStatus().name(), n.getAmount())).toList());
        });
    }
}
