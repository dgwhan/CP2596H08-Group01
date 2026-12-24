package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.*;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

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
                         List<Line> lines, List<Payment> payments, List<Adjustment> adjustments) {}

    @Transactional(readOnly = true)
    public Optional<Detail> find(Long id) {
        return invoices.findById(id).map(invoice -> {
            var notes = adjustments.findByInvoiceIdOrderByCreatedAtAscIdAsc(id);
            BigDecimal net = notes.stream().filter(n -> n.getStatus() == RequestStatus.APPROVED)
                    .map(n -> n.getDirection() == AdjustmentDirection.DECREASE ? n.getAmount().negate() : n.getAmount())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new Detail(invoice.getInvoiceNo(), invoice.getCustomer().getName(), invoice.getContract().getContractNo(),
                    invoice.getPeriodFrom(), invoice.getPeriodTo(), invoice.getIssueDate(), invoice.getDueDate(),
                    invoice.getStatus(), invoice.getTotalAmount(), net, invoice.getTotalAmount().add(net),
                    invoice.getPaidAmount(), ArInvoiceBalance.outstanding(invoice, net),
                    lines.findByInvoiceIdOrderById(id).stream().map(l -> new Line(l.getOrder().getWaybillNo(),
                            l.getFeeAmount(), l.getSurchargeAmount(), l.getDiscountAmount(), l.getLineTotal())).toList(),
                    payments.findByInvoiceIdOrderById(id).stream().map(p -> new Payment(
                            p.getPayment().getPaidAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate(),
                            p.getPayment().getMethod(), p.getPayment().getReferenceNo(), p.getAmount())).toList(),
                    notes.stream().map(n -> new Adjustment(n.getDirection().name(), n.getReason(),
                            n.getStatus().name(), n.getAmount())).toList());
        });
    }
}
