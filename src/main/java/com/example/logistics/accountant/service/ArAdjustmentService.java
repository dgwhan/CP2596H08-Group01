package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.AdjustDebtRequest;
import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.AdjustmentNote;
import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Records approved adjustments and refreshes invoice balances. */
@Service
@RequiredArgsConstructor
public class ArAdjustmentService {
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999999.99");
    private final ArInvoiceRepository invoices;
    private final ArAdjustmentNoteRepository adjustments;
    private final UserAccountRepository users;
    private final AuditService audit;

    /**
     * Applies an approved adjustment while holding the invoice lock.
     *
     * @param request adjustment details
     * @param actorEmail account recording and approving the adjustment
     * @return adjustment ID
     */
    @Transactional
    public Long apply(AdjustDebtRequest request, String actorEmail) {
        validate(request);
        Invoice invoice = invoices.lockInvoice(request.invoiceId())
                .orElseThrow(() -> new ArBillingException("Invoice not found."));
        if (invoice.getStatus() == InvoiceStatus.DRAFT || invoice.getStatus() == InvoiceStatus.VOID) {
            throw new ArBillingException("Only issued invoices can be adjusted.");
        }
        BigDecimal net = approvedNet(invoice.getId());
        BigDecimal outstanding = ArInvoiceBalance.outstanding(invoice, net);
        if (request.direction() == AdjustmentDirection.DECREASE && request.amount().compareTo(outstanding) > 0) {
            throw new ArBillingException("The decrease exceeds the invoice's outstanding balance.");
        }
        UserAccount actor = users.findByEmailIgnoreCase(actorEmail)
                .orElseThrow(() -> new ArBillingException("Recording account not found."));
        AdjustmentNote note = adjustments.save(note(request, invoice, actor));
        BigDecimal change = request.direction() == AdjustmentDirection.DECREASE
                ? request.amount().negate() : request.amount();
        ArInvoiceBalance.refreshStatus(invoice, net.add(change));
        audit.record(actor, "ADJUSTMENT_NOTE", note.getId(), "APPROVE", null,
                Map.of("invoiceId", invoice.getId(), "direction", request.direction().name(),
                        "amount", request.amount()));
        return note.getId();
    }

    private BigDecimal approvedNet(Long invoiceId) {
        List<AdjustmentNote> notes = adjustments.findByInvoiceIdOrderByCreatedAtAscIdAsc(invoiceId);
        return notes.stream().filter(note -> note.getStatus() == RequestStatus.APPROVED)
                .map(note -> note.getDirection() == AdjustmentDirection.DECREASE
                        ? note.getAmount().negate() : note.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static AdjustmentNote note(AdjustDebtRequest request, Invoice invoice, UserAccount actor) {
        AdjustmentNote note = new AdjustmentNote();
        note.setInvoice(invoice);
        note.setCreatedBy(actor);
        note.setApprovedBy(actor);
        note.setDirection(request.direction());
        note.setAmount(request.amount());
        note.setReason(request.reason().trim());
        note.setDocumentUrl(request.documentUrl().trim());
        note.setStatus(RequestStatus.APPROVED);
        return note;
    }

    private static void validate(AdjustDebtRequest request) {
        if (request.invoiceId() == null || request.direction() == null || request.amount() == null) {
            throw new ArBillingException("Invoice, direction, and amount are required.");
        }
        if (request.amount().signum() <= 0 || request.amount().compareTo(MAX_AMOUNT) > 0
                || request.amount().stripTrailingZeros().scale() > 2) {
            throw new ArBillingException("Enter a positive amount with at most two decimal places.");
        }
        if (request.reason() == null || request.reason().isBlank() || request.reason().length() > 255
                || request.documentUrl() == null || request.documentUrl().isBlank()
                || request.documentUrl().length() > 500) {
            throw new ArBillingException("A reason and document are required.");
        }
    }
}
