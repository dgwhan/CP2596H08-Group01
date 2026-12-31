package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArInvoiceLineRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.accountant.repository.ArPaymentAllocationRepository;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.complaint.repository.CompensationRepository;
import com.example.logistics.entities.Compensation;
import com.example.logistics.entities.AdjustmentNote;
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
import java.util.Map;
import java.util.stream.Collectors;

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
    private final OrderStatusHistoryRepository history;
    private final ArDocumentService documents;
    private final CompensationRepository compensations;

    public record Line(Long orderId, String waybill, LocalDate completedOn, BigDecimal fee, BigDecimal surcharge,
                       BigDecimal discount, BigDecimal total) {}
    public record OrderContext(Long customerId, Long contractId) {}
    public record Payment(Long allocationId, LocalDate date, String method, String reference,
                          BigDecimal amount, boolean hasDocument) {}
    public record Adjustment(Long id, LocalDate date, String direction, String reference, String reason, String status,
                             BigDecimal amount, boolean hasDocument) {}
    public record Detail(String invoiceNo, Long customerId, String customer, String contract,
                         LocalDate periodFrom, LocalDate periodTo,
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
        var page = lines.findByInvoiceIdAndOrderWaybillNoContainingIgnoreCaseOrderByIdAsc(invoiceId, query, pageable);
        var ids = page.getContent().stream().map(l -> l.getOrder().getId()).toList();
        Map<Long, LocalDate> completed = ids.isEmpty() ? Map.of() : history.findCompletions(ids,
                List.of(OrderStatus.DELIVERED, OrderStatus.RETURNED)).stream().collect(Collectors.toMap(
                OrderStatusHistoryRepository.Completion::getOrderId,
                c -> c.getCompletedAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate()));
        return page.map(l -> new Line(l.getOrder().getId(), l.getOrder().getWaybillNo(),
                        completed.get(l.getOrder().getId()), l.getFeeAmount(), l.getSurchargeAmount(),
                        l.getDiscountAmount(), l.getLineTotal()));
    }

    /**
     * Resolves the billing context for an order belonging to the invoice.
     *
     * @param invoiceId invoice ID
     * @param orderId order ID
     * @return billing context when the invoice contains the order
     */
    @Transactional(readOnly = true)
    public Optional<OrderContext> orderContext(Long invoiceId, Long orderId) {
        if (!lines.existsByInvoiceIdAndOrderId(invoiceId, orderId)) {
            return Optional.empty();
        }
        return invoices.findById(invoiceId)
                .map(invoice -> new OrderContext(invoice.getCustomer().getId(), invoice.getContract().getId()));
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
            var linkedCompensations = compensations.findByInvoiceId(id);
            BigDecimal net = notes.stream().filter(n -> n.getStatus() == RequestStatus.APPROVED)
                    .map(n -> n.getDirection() == AdjustmentDirection.DECREASE ? n.getAmount().negate() : n.getAmount())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new Detail(invoice.getInvoiceNo(), invoice.getCustomer().getId(), invoice.getCustomer().getName(),
                    invoice.getContract().getContractNo(),
                    invoice.getPeriodFrom(), invoice.getPeriodTo(), invoice.getIssueDate(), invoice.getDueDate(),
                    invoice.getStatus(), invoice.getTotalAmount(), net, invoice.getTotalAmount().add(net),
                    invoice.getPaidAmount(), ArInvoiceBalance.outstanding(invoice, net),
                    lines.countByInvoiceId(id),
                    payments.findByInvoiceIdOrderById(id).stream().map(p -> new Payment(p.getId(),
                            p.getPayment().getPaidAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate(),
                            p.getPayment().getMethod(), p.getPayment().getReferenceNo(), p.getAmount(),
                            documents.isStored(p.getPayment().getDocumentUrl()))).toList(),
                    notes.stream().map(n -> new Adjustment(n.getId(),
                            n.getCreatedAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate(), n.getDirection().name(),
                            adjustmentReference(n, linkedCompensations), n.getReason(),
                            n.getStatus().name(), n.getAmount(), documents.isStored(n.getDocumentUrl()))).toList());
        });
    }

    private static String adjustmentReference(AdjustmentNote note, List<Compensation> compensations) {
        return compensations.stream()
                .map(c -> c.getComplaint().getComplaintNo())
                .filter(number -> note.getReason() != null && note.getReason().startsWith(number + ": "))
                .findFirst().orElse("ADJ-" + note.getId());
    }
}
