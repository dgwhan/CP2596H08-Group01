package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.Optional;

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
    private final ChangeRequestService service = new ChangeRequestService(
            requests, users, senders, customers, documents, audit, json);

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

        service.approve("admin@test", r.getId(), null);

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

        assertThatThrownBy(() -> service.approve("admin@test", r.getId(), null))
                .hasMessageContaining("tax code");
        assertThat(customer.getCustomerType()).isEqualTo(CustomerType.INDIVIDUAL);
    }

    @Test
    void rejectNeedsReasonAndRequestCanOnlyBeReviewedOnce() {
        ChangeRequest r = submitted(CUSTOMER, Map.of("name", "Chau Moi"));
        assertThatThrownBy(() -> service.reject("admin@test", r.getId(), " ")).hasMessageContaining("Reason");

        service.reject("admin@test", r.getId(), "Name does not match");
        assertThat(r.getStatus()).isEqualTo(ChangeRequestStatus.REJECTED);
        assertThat(r.getReviewNote()).isEqualTo("Name does not match");
        assertThatThrownBy(() -> service.approve("admin@test", r.getId(), null))
                .hasMessageContaining("already been reviewed");
        assertThat(customer.getName()).isEqualTo("Le Chau");
    }

    @Test
    void bankAccountNoLongerGoesThroughReview() {
        assertThatThrownBy(() -> service.submit("me@test", "BANK_ACCOUNT", Map.of(), mock(MultipartFile.class)))
                .hasMessageContaining("Unknown request type");

        ChangeRequest old = submitted(CUSTOMER, Map.of("name", "Chau Moi"));
        old.setEntityType("BANK_ACCOUNT"); // yêu cầu cũ còn trong DB
        assertThatThrownBy(() -> service.approve("admin@test", old.getId(), null)).hasMessageContaining("not found");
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
