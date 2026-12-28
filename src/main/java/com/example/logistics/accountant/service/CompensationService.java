package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.ArInvoiceListItem;
import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.complaint.repository.CompensationRepository;
import com.example.logistics.entities.AdjustmentNote;
import com.example.logistics.entities.Compensation;
import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.CompensationStatus;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * SND-4: hạch toán bồi thường đã duyệt bằng điều chỉnh giảm trên hóa đơn (ACC-3).
 * shortcut: chưa trừ được vào kỳ đối soát COD, thêm khi có module ACC-4 (compensation.statement_id đã sẵn).
 */
@Service
@RequiredArgsConstructor
public class CompensationService {
    private final CompensationRepository compensations;
    private final ArInvoiceRepository invoices;
    private final ArAdjustmentNoteRepository adjustments;
    private final ArInvoiceService receivables;
    private final UserAccountRepository users;
    private final AuditService audit;

    /** {@code invoices}: hóa đơn của khách còn nợ đủ để trừ hết khoản này. */
    public record Unbooked(Compensation compensation, List<ArInvoiceListItem> invoices) {}

    @Transactional(readOnly = true)
    public List<Unbooked> unbooked() {
        List<ArInvoiceListItem> all = receivables.listView(null, null, "ALL").invoices();
        return compensations.findByStatusOrderById(CompensationStatus.APPROVED).stream()
                .map(c -> new Unbooked(c, all.stream().filter(i -> covers(i, c)).toList())).toList();
    }

    @Transactional
    public void book(String accountantEmail, Long compensationId, Long invoiceId, String reason) {
        Compensation c = compensations.lockById(compensationId)
                .orElseThrow(() -> new IllegalArgumentException("Compensation not found."));
        if (c.getStatus() != CompensationStatus.APPROVED) {
            throw new IllegalStateException("This compensation was already booked.");
        }
        Invoice invoice = invoices.lockById(invoiceId)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found."));
        ArInvoiceListItem item = receivables.listView(null, null, "ALL").invoices().stream()
                .filter(i -> i.invoice().getId().equals(invoiceId) && covers(i, c)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Choose an invoice of this customer with a balance that covers the compensation."));
        String complaintNo = c.getComplaint().getComplaintNo();
        UserAccount actor = users.findByEmailIgnoreCase(accountantEmail).orElseThrow();

        AdjustmentNote note = new AdjustmentNote();
        note.setInvoice(invoice);
        note.setCreatedBy(actor);
        note.setApprovedBy(actor);
        note.setDirection(AdjustmentDirection.DECREASE);
        note.setAmount(c.getAmount());
        note.setReason(complaintNo + ": " + Forms.required(reason, 230, "Reason"));
        note.setStatus(RequestStatus.APPROVED); // Admin đã duyệt số tiền ở khiếu nại
        adjustments.save(note);
        if (item.balance().compareTo(c.getAmount()) == 0) invoice.setStatus(InvoiceStatus.PAID);

        c.setInvoice(invoice);
        c.setStatus(CompensationStatus.ISSUED);
        audit.record(actor, "COMPENSATION", c.getId(), "BOOK", null, Map.of("complaintNo", complaintNo,
                "invoiceNo", invoice.getInvoiceNo(), "amount", c.getAmount(), "reason", note.getReason()));
    }

    private static boolean covers(ArInvoiceListItem i, Compensation c) {
        return i.invoice().getStatus() != InvoiceStatus.VOID && i.invoice().getStatus() != InvoiceStatus.DRAFT
                && i.invoice().getCustomer().getId().equals(c.getComplaint().getOrder().getCustomer().getId())
                && i.balance().compareTo(c.getAmount()) >= 0;
    }
}
