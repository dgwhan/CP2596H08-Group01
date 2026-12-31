package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.RecordPaymentRequest;
import com.example.logistics.accountant.dto.ConfirmPaymentProofRequest;
import com.example.logistics.accountant.repository.ArPaymentRepository;
import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.repository.PaymentProofRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.PaymentProof;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.RequestStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PaymentProofServiceTest {
    private static final LocalDate DAY = LocalDate.of(2026, 1, 2);
    private final PaymentProofRepository proofs = mock(PaymentProofRepository.class);
    private final SenderBillingService billing = mock(SenderBillingService.class);
    private final ArPaymentService payments = mock(ArPaymentService.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final ArPaymentRepository recorded = mock(ArPaymentRepository.class);
    private final PaymentProofService service = new PaymentProofService(proofs, billing, payments, users, mock(AuditService.class), recorded);
    private final ConfirmPaymentProofRequest confirmation = new ConfirmPaymentProofRequest(new BigDecimal("350"), DAY, "BANK1", 0L);
    private final PaymentProof proof = new PaymentProof();

    @BeforeEach
    void setUp() {
        Invoice invoice = new Invoice();
        invoice.setId(5L);
        when(billing.ownInvoice("me@test", 5L)).thenReturn(Optional.of(new SenderBillingService.Item(invoice, new BigDecimal("1000"))));
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(new UserAccount()));
        proof.setId(9L);
        proof.setInvoice(invoice);
        proof.setAmount(new BigDecimal("400"));
        proof.setPaidOn(DAY);
        proof.setReferenceNo("FT1");
        proof.setDocumentUrl("a.pdf");
        proof.setVersion(0L);
        when(payments.record(any(), any())).thenReturn(12L);
        when(proofs.lockById(9L)).thenReturn(Optional.of(proof));
        when(proofs.customerId(9L)).thenReturn(7L);
    }

    @Test
    void refusesWrongAmountsFutureDatesOtherCustomersAndASecondPendingSlip() {
        assertThatThrownBy(() -> submit(5L, "0", DAY)).hasMessageContaining("greater than zero");
        assertThatThrownBy(() -> submit(5L, "1000.01", DAY)).hasMessageContaining("more than what is left");
        assertThatThrownBy(() -> submit(5L, "10", LocalDate.now().plusDays(2))).hasMessageContaining("date");
        assertThatThrownBy(() -> submit(6L, "10", DAY)).hasMessageContaining("not found");
        verify(proofs, never()).save(any());

        submit(5L, "1000", DAY);
        verify(proofs).save(any());
        verifyNoInteractions(payments); // gửi chứng từ chưa làm giảm nợ
        when(proofs.existsByInvoiceIdAndStatus(5L, RequestStatus.PENDING)).thenReturn(true);
        assertThatThrownBy(() -> submit(5L, "10", DAY)).hasMessageContaining("still checking");
    }

    @Test
    void approvingRecordsExactlyOnePayment() {
        service.approve("acc@test", 9L, confirmation);
        verify(payments).record(new RecordPaymentRequest(7L, 5L, new BigDecimal("350"), DAY, "BANK_TRANSFER", "BANK1", "a.pdf"), "acc@test");
        assertThat(proof.getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThatThrownBy(() -> service.approve("acc@test", 9L, confirmation)).hasMessageContaining("already reviewed");
        assertThatThrownBy(() -> service.reject("acc@test", 9L, "x")).hasMessageContaining("already reviewed");
        verify(payments, times(1)).record(any(), any());
    }

    @Test
    void slipStaysPendingWhenThePaymentCannotBeRecorded() {
        when(payments.record(any(), any())).thenThrow(new ArBillingException("exceeds"));
        assertThatThrownBy(() -> service.approve("acc@test", 9L, confirmation)).hasMessageContaining("exceeds");
        assertThat(proof.getStatus()).isEqualTo(RequestStatus.PENDING);
        assertThatThrownBy(() -> service.reject("acc@test", 9L, " ")).hasMessageContaining("Reason");
    }

    private void submit(Long invoice, String amount, LocalDate day) {
        service.submit("me@test", invoice, new BigDecimal(amount), day, "FT1", "a.pdf");
    }
}
