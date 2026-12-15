package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.BankAccountRepository;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.repository.CustomerRepository;
import com.example.logistics.sender.repository.SenderAccountRepository;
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
    private final SenderAccountRepository senderAccounts = mock(SenderAccountRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final BankAccountRepository bankAccounts = mock(BankAccountRepository.class);
    private final DocumentStore documents = mock(DocumentStore.class);
    private final AuditService audit = mock(AuditService.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final ChangeRequestService service = new ChangeRequestService(
            requests, users, senders, senderAccounts, customers, bankAccounts, documents, audit, json);

    private final Customer customer = new Customer();
    private final SenderAccount sender = new SenderAccount();

    @BeforeEach
    void setUp() {
        customer.setId(21L);
        customer.setName("Le Chau");
        customer.setCustomerType(CustomerType.INDIVIDUAL);
        sender.setCustomer(customer);
        sender.setDisplayName("Le Chau");
        when(senders.current("me@test")).thenReturn(sender);
        when(senderAccounts.findByCustomerId(21L)).thenReturn(Optional.of(sender));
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

        service.approve("admin@test", CUSTOMER, r.getId(), null);

        assertThat(customer.getCustomerType()).isEqualTo(CustomerType.BUSINESS);
        assertThat(customer.getTaxCode()).isEqualTo("0312345678");
        assertThat(customer.getName()).isEqualTo("Chau Co");
        assertThat(sender.getDisplayName()).isEqualTo("Chau Co");
        assertThat(r.getStatus()).isEqualTo(ChangeRequestStatus.APPROVED);
        verify(audit).record(any(), eq("CUSTOMER"), eq(21L), eq("APPROVE_LEGAL_CHANGE"), any(), any());
    }

    @Test
    void duplicateTaxCodeBlocksApproval() {
        ChangeRequest r = submitted(CUSTOMER, Map.of("upgrade", "true", "name", "Chau Co",
                "taxCode", "0312345678", "representativeName", "Le Chau"));
        when(customers.existsByTaxCodeAndIdNot("0312345678", 21L)).thenReturn(true);

        assertThatThrownBy(() -> service.approve("admin@test", CUSTOMER, r.getId(), null))
                .hasMessageContaining("tax code");
        assertThat(customer.getCustomerType()).isEqualTo(CustomerType.INDIVIDUAL);
    }

    @Test
    void approvedBankAccountBecomesDefaultFromTodayAndOldOneIsKept() {
        BankAccount old = new BankAccount();
        old.setBankName("VCB");
        old.setAccountNumber("111111");
        old.setDefault(true);
        when(bankAccounts.findByCustomerId(21L)).thenReturn(List.of(old));
        ChangeRequest r = submitted(BANK, Map.of("bankName", "ACB", "accountNumber", "222222", "accountHolder", "LE CHAU"));

        service.approve("acc@test", BANK, r.getId(), "ok");

        ArgumentCaptor<BankAccount> saved = ArgumentCaptor.forClass(BankAccount.class);
        verify(bankAccounts).save(saved.capture());
        assertThat(old.isDefault()).isFalse();
        assertThat(old.isActive()).isTrue();
        assertThat(saved.getValue().isDefault()).isTrue();
        assertThat(saved.getValue().getEffectiveFrom()).isEqualTo(LocalDate.now());
        assertThat(sender.getBankAccount()).isSameAs(saved.getValue());
    }

    @Test
    void correctingHolderOfCurrentAccountKeepsItsEffectiveDate() {
        LocalDate since = LocalDate.now().minusMonths(2);
        BankAccount current = new BankAccount();
        current.setBankName("ACB");
        current.setAccountNumber("222222");
        current.setDefault(true);
        current.setEffectiveFrom(since);
        when(bankAccounts.findByCustomerId(21L)).thenReturn(List.of(current));
        ChangeRequest r = submitted(BANK, Map.of("bankName", "ACB", "accountNumber", "222222", "accountHolder", "NEW"));

        service.approve("acc@test", BANK, r.getId(), null);

        assertThat(current.getAccountHolder()).isEqualTo("NEW");
        assertThat(current.isDefault()).isTrue();
        assertThat(current.getEffectiveFrom()).isEqualTo(since);
    }

    @Test
    void rejectNeedsReasonAndRequestCanOnlyBeReviewedOnceByTheRightRole() {
        ChangeRequest r = submitted(BANK, Map.of("bankName", "ACB", "accountNumber", "222222", "accountHolder", "X"));

        assertThatThrownBy(() -> service.approve("admin@test", CUSTOMER, r.getId(), null))
                .hasMessageContaining("not found"); // Admin không duyệt được yêu cầu ngân hàng
        assertThatThrownBy(() -> service.reject("acc@test", BANK, r.getId(), " "))
                .hasMessageContaining("Reason");

        service.reject("acc@test", BANK, r.getId(), "Name does not match");
        assertThat(r.getStatus()).isEqualTo(ChangeRequestStatus.REJECTED);
        assertThat(r.getReviewNote()).isEqualTo("Name does not match");
        assertThatThrownBy(() -> service.approve("acc@test", BANK, r.getId(), null))
                .hasMessageContaining("already been reviewed");
        verifyNoInteractions(bankAccounts);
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
