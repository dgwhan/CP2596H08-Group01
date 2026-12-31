package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.RecordPaymentRequest;
import com.example.logistics.accountant.dto.ConfirmPaymentProofRequest;
import com.example.logistics.accountant.repository.ArPaymentRepository;
import com.example.logistics.accountant.repository.PaymentProofRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.PaymentProof;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;

/** ACC-3: Sender gửi chứng từ chuyển khoản, Accountant đối chiếu rồi mới ghi nhận thanh toán. */
@Service
@RequiredArgsConstructor
public class PaymentProofService {
    private final PaymentProofRepository proofs;
    private final SenderBillingService billing;
    private final ArPaymentService payments;
    private final UserAccountRepository users;
    private final AuditService audit;
    private final ArPaymentRepository recordedPayments;

    @Transactional
    public void submit(String senderEmail, Long invoiceId, BigDecimal amount, LocalDate paidOn, String referenceNo,
                       String documentUrl) {
        SenderBillingService.Item item = billing.ownInvoice(senderEmail, invoiceId)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found."));
        Forms.number(amount, 12, 2, "Amount");
        if (amount.signum() <= 0) throw new IllegalArgumentException("Amount must be greater than zero.");
        if (amount.compareTo(item.balance()) > 0) {
            throw new IllegalArgumentException("The amount is more than what is left to pay on this invoice.");
        }
        if (paidOn == null || paidOn.isAfter(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")))) {
            throw new IllegalArgumentException("Enter the date you made the transfer.");
        }
        if (proofs.existsByInvoiceIdAndStatus(invoiceId, RequestStatus.PENDING)) {
            throw new IllegalStateException("KARGO is still checking your previous slip for this invoice.");
        }
        PaymentProof p = new PaymentProof();
        p.setInvoice(item.invoice());
        p.setSubmittedBy(user(senderEmail));
        p.setAmount(amount);
        p.setPaidOn(paidOn);
        p.setReferenceNo(Forms.required(referenceNo, 50, "Transfer reference"));
        p.setDocumentUrl(documentUrl);
        proofs.save(p);
    }

    /** Ghi nhận thanh toán đúng hóa đơn; hóa đơn không còn nợ đủ thì {@code record} chặn lại. */
    @Transactional
    public void approve(String accountantEmail, Long id, ConfirmPaymentProofRequest request) {
        PaymentProof p = pending(id);
        checkVersion(p, request.version());
        String reference = Forms.required(request.bankReference(), 50, "Bank reference").toUpperCase(java.util.Locale.ROOT);
        if (proofs.existsByBankReferenceIgnoreCase(reference)
                || recordedPayments.existsByMethodAndReferenceNoIgnoreCase("BANK_TRANSFER", reference)) {
            throw new IllegalArgumentException("This bank reference has already been recorded.");
        }
        // không nạp hóa đơn trước khi record() khóa nó, nếu không số đã trả có thể là số cũ
        Long paymentId = payments.record(new RecordPaymentRequest(proofs.customerId(id), p.getInvoice().getId(),
                request.amount(), request.transactionDate(), "BANK_TRANSFER", reference, p.getDocumentUrl()), accountantEmail);
        p.setBankReference(reference);
        p.setPayment(recordedPayments.getReferenceById(paymentId));
        review(p, accountantEmail, RequestStatus.APPROVED, "Payment " + paymentId);
    }

    @Transactional
    public void reject(String accountantEmail, Long id, String reason) {
        String note = Forms.required(reason, 255, "Reason");
        PaymentProof p = pending(id);
        review(p, accountantEmail, RequestStatus.REJECTED, note);
        p.setReviewNote(note);
    }

    private void review(PaymentProof p, String email, RequestStatus result, String note) {
        UserAccount actor = user(email);
        p.setStatus(result);
        p.setReviewedBy(actor);
        p.setReviewedAt(Instant.now());
        audit.record(actor, "PAYMENT_PROOF", p.getId(), result.name(), Map.of("status", RequestStatus.PENDING),
                Map.of("status", result, "note", note));
    }

    private PaymentProof pending(Long id) {
        PaymentProof p = proofs.lockById(id).orElseThrow(() -> new IllegalArgumentException("Payment slip not found."));
        if (p.getStatus() != RequestStatus.PENDING) throw new IllegalStateException("This slip was already reviewed.");
        return p;
    }

    private static void checkVersion(PaymentProof proof, Long version) {
        if (version == null || !version.equals(proof.getVersion())) {
            throw new IllegalStateException("This slip has changed. Reload it before confirming.");
        }
    }

    private UserAccount user(String email) {
        return users.findByEmailIgnoreCase(email).orElseThrow();
    }
}
