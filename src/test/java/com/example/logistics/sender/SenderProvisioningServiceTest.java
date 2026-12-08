package com.example.logistics.sender;

import com.example.logistics.auth.repository.RoleRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.sender.repository.SenderAccountRepository;
import com.example.logistics.sender.service.SenderCreated;
import com.example.logistics.sender.service.SenderProvisioningService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SenderProvisioningServiceTest {
    private final SenderAccountRepository senders = mock(SenderAccountRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SenderProvisioningService service =
            new SenderProvisioningService(senders, users, roles, encoder, events);

    @Test
    void newCustomerGetsAccountThatMustChangeItsTemporaryPassword() {
        when(roles.findByCode("SENDER")).thenReturn(Optional.of(new Role()));
        when(senders.findByCustomerId(any())).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
        Customer customer = new Customer();
        customer.setName("Acme");
        customer.setEmail("Shop@Acme.test");
        Contract contract = new Contract();
        contract.setCustomer(customer);
        contract.setStatus(ContractStatus.ACTIVE);

        service.provision(contract);

        ArgumentCaptor<UserAccount> user = ArgumentCaptor.forClass(UserAccount.class);
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(users).save(user.capture());
        verify(events).publishEvent(event.capture());
        SenderCreated created = (SenderCreated) event.getValue();
        assertThat(user.getValue().getEmail()).isEqualTo("shop@acme.test");
        assertThat(user.getValue().isMustChangePassword()).isTrue();
        assertThat(encoder.matches(created.tempPassword(), user.getValue().getPasswordHash())).isTrue();
    }
}
