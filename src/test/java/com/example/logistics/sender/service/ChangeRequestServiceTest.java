package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.BankAccountRepository;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.logistics.sender.service.ChangeRequestService.BANK;
import static com.example.logistics.sender.service.ChangeRequestService.CUSTOMER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChangeRequestServiceTest {
    private final ChangeRequestRepository requests = mock(ChangeRequestRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final SenderService senders = mock(SenderService.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final DocumentStore documents = mock(DocumentStore.class);
    private final AuditService audit = mock(AuditService.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final BankAccountRepository bankAccounts = mock(BankAccountRepository.class);
    private final ChangeRequestService service = new ChangeRequestService(requests, users, senders, documents, json);
    private final ChangeReviewService review = new ChangeReviewService(requests, service,
            new BankAccountService(bankAccounts), customers, users, documents, audit);

    private final Customer customer = new Customer();

    @BeforeEach
    void setUp() {
        customer.setId(21L);
        customer.setName("Le Chau");
        customer.setCustomerType(CustomerType.INDIVIDUAL);
        when(senders.current("me@test")).thenReturn(customer);
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(new UserAccount()));
        when(documents.save(any())).thenReturn("doc.pdf");
    }

    @Test
    void individualUpgradeNeedsBusinessFieldsAndApprovalMakesItBusiness() {
        Map<String, String> input = Map.of("upgrade", "true", "name", "Chau Co");
        assertThatThrownBy(() -> service.submit("me@test", CUSTOMER, input, mock(MultipartFile.class)))
                .hasMessageContaining("Tax code");

        ChangeRequest r = submitted(CUSTOMER, Map.of("upgrade", "true", "name", "Chau Co",
                "taxCode", "0312345678", "representativeName", "Le Chau"));
        assertThat(service.read(r).fields()).containsEntry("customerType", "BUSINESS");
        assertThat(customer.getCustomerType()).isEqualTo(CustomerType.INDIVIDUAL); // chưa duyệt thì chưa đổi

        review.approve("admin@test", CUSTOMER, r.getId(), null);

        assertThat(customer.getCustomerType()).isEqualTo(CustomerType.BUSINESS);
        assertThat(customer.getTaxCode()).isEqualTo("0312345678");
        assertThat(customer.getName()).isEqualTo("Chau Co");
        assertThat(r.getStatus()).isEqualTo(ChangeRequestStatus.APPROVED);
        verify(audit).record(any(), eq("CUSTOMER"), eq(21L), eq("APPROVE_LEGAL_CHANGE"), any(), any());
    }

    @Test
    void duplicateTaxCodeBlocksApproval() {
        ChangeRequest r = submitted(CUSTOMER, Map.of("upgrade", "true", "name", "Chau Co",
                "taxCode", "0312345678", "representativeName", "Le Chau"));
        when(customers.existsByTaxCodeAndIdNot("0312345678", 21L)).thenReturn(true);

        assertThatThrownBy(() -> review.approve("admin@test", CUSTOMER, r.getId(), null))
                .hasMessageContaining("tax code");
        assertThat(customer.getCustomerType()).isEqualTo(CustomerType.INDIVIDUAL);
    }

    @Test
    void rejectNeedsReasonAndRequestCanOnlyBeReviewedOnce() {
        ChangeRequest r = submitted(CUSTOMER, Map.of("name", "Chau Moi"));
        assertThatThrownBy(() -> review.reject("admin@test", CUSTOMER, r.getId(), " ")).hasMessageContaining("Reason");

        review.reject("admin@test", CUSTOMER, r.getId(), "Name does not match");
        assertThat(r.getStatus()).isEqualTo(ChangeRequestStatus.REJECTED);
        assertThat(r.getReviewNote()).isEqualTo("Name does not match");
        assertThatThrownBy(() -> review.approve("admin@test", CUSTOMER, r.getId(), null))
                .hasMessageContaining("already been reviewed");
        assertThat(customer.getName()).isEqualTo("Le Chau");
    }

    @Test
    void bankAccountChangesOnlyAfterTheAccountantApproves() {
        BankAccount old = bank("VCB", "111111", LocalDate.now().minusMonths(2));
        when(bankAccounts.findByCustomerId(21L)).thenReturn(List.of(old));
        customer.setBankAccount(old);
        ChangeRequest r = submitted(BANK, Map.of("bankName", "ACB", "accountNumber", "222222", "accountHolder", "LE CHAU"));
        assertThat(customer.getBankAccount()).isSameAs(old);
        assertThat(service.old(r)).containsEntry("accountNumber", "111111");
        assertThatThrownBy(() -> review.approve("admin@test", CUSTOMER, r.getId(), null))
                .hasMessageContaining("not found"); // Admin không duyệt được yêu cầu ngân hàng
        verifyNoInteractions(bankAccounts);

        review.approve("acc@test", BANK, r.getId(), "ok");

        BankAccount now = customer.getBankAccount();
        verify(bankAccounts).save(now);
        assertThat(now.getAccountNumber()).isEqualTo("222222");
        assertThat(now.isDefault()).isTrue();
        assertThat(now.getEffectiveFrom()).isEqualTo(LocalDate.now());
        assertThat(old.isDefault()).isFalse();
        assertThat(old.isActive()).isTrue(); // kỳ đang chạy vẫn trả vào đây
        verify(audit).record(any(), eq("CUSTOMER"), eq(21L), eq("APPROVE_BANK_ACCOUNT"), any(), any());
    }

    @Test
    void correctingTheHolderKeepsTheEffectiveDate() {
        LocalDate since = LocalDate.now().minusMonths(2);
        BankAccount current = bank("ACB", "222222", since);
        when(bankAccounts.findByCustomerId(21L)).thenReturn(List.of(current));
        ChangeRequest r = submitted(BANK, Map.of("bankName", "acb", "accountNumber", "222222", "accountHolder", "NEW"));
        review.approve("acc@test", BANK, r.getId(), null);
        assertThat(customer.getBankAccount()).isSameAs(current);
        assertThat(current.getAccountHolder()).isEqualTo("NEW");
        assertThat(current.getEffectiveFrom()).isEqualTo(since);
    }

    @Test
    void anyPendingSensitiveChangeHoldsCodPayouts() {
        assertThat(service.isPayoutOnHold(21L)).isFalse();
        when(requests.existsByCustomerIdAndStatus(21L, ChangeRequestStatus.PENDING)).thenReturn(true);
        assertThat(service.isPayoutOnHold(21L)).isTrue();
    }

    @Test
    void badAccountNumberIsNotSubmitted() {
        assertThatThrownBy(() -> service.submit("me@test", BANK, Map.of("bankName", "ACB", "accountNumber", "12-34",
                "accountHolder", "X"), mock(MultipartFile.class))).hasMessageContaining("digits");
        verify(requests, never()).save(any());
    }

    private static BankAccount bank(String name, String number, LocalDate since) {
        BankAccount b = new BankAccount();
        b.setBankName(name);
        b.setAccountNumber(number);
        b.setAccountHolder("LE CHAU");
        b.setDefault(true);
        b.setEffectiveFrom(since);
        return b;
    }

    private ChangeRequest submitted(String type, Map<String, String> input) {
        service.submit("me@test", type, input, mock(MultipartFile.class));
        ArgumentCaptor<ChangeRequest> c = ArgumentCaptor.forClass(ChangeRequest.class);
        verify(requests, atLeastOnce()).save(c.capture());
        ChangeRequest r = c.getValue();
        r.setId(99L);
        when(requests.lockById(99L)).thenReturn(Optional.of(r));
        return r;
    }
}
