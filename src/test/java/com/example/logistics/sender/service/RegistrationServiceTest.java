package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.RoleRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.CustomerStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.CustomerRepository;
import com.example.logistics.sender.repository.SenderAccountRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final SenderAccountRepository senders = mock(SenderAccountRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final RegistrationService service = new RegistrationService(
            customers, senders, users, roles, new BCryptPasswordEncoder(), events);

    @Test
    void registersUnverifiedIndividualWithoutContract() {
        when(roles.findByCode("SENDER")).thenReturn(Optional.of(new Role()));
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());

        service.register("Nguyen An", "An@Mail.test", "0912345678", "secret123", "secret123");

        ArgumentCaptor<Customer> c = ArgumentCaptor.forClass(Customer.class);
        ArgumentCaptor<UserAccount> u = ArgumentCaptor.forClass(UserAccount.class);
        ArgumentCaptor<SenderAccount> s = ArgumentCaptor.forClass(SenderAccount.class);
        ArgumentCaptor<VerifyEmail> e = ArgumentCaptor.forClass(VerifyEmail.class);
        verify(customers).save(c.capture());
        verify(users).save(u.capture());
        verify(senders).save(s.capture());
        verify(events).publishEvent(e.capture());

        assertThat(c.getValue().getCustomerType()).isEqualTo(CustomerType.INDIVIDUAL);
        assertThat(c.getValue().getStatus()).isEqualTo(CustomerStatus.PENDING);
        assertThat(u.getValue().getEmail()).isEqualTo("an@mail.test");
        assertThat(u.getValue().getEmailVerifiedAt()).isNull();
        assertThat(s.getValue().getContract()).isNull();
        // DB chỉ giữ hash của token gửi qua mail
        assertThat(u.getValue().getVerifyTokenHash()).isEqualTo(RegistrationService.hash(e.getValue().token()));
    }

    @Test
    void rejectsTakenEmailAndWeakPassword() {
        when(users.findByEmailIgnoreCase("an@mail.test")).thenReturn(Optional.of(new UserAccount()));
        assertThatThrownBy(() -> service.register("An", "an@mail.test", "0912345678", "secret123", "secret123"))
                .hasMessageContaining("already registered");
        assertThatThrownBy(() -> service.register("An", "b@mail.test", "0912345678", "short", "short"))
                .hasMessageContaining("8 to 72");
        verifyNoInteractions(customers, events);
    }

    @Test
    void verifyActivatesAccountOnceAndRejectsExpiredLink() {
        UserAccount u = pending(Instant.now().plusSeconds(60));
        when(users.findByVerifyTokenHash(RegistrationService.hash("tok"))).thenReturn(Optional.of(u));

        assertThat(service.verify("tok")).isTrue();
        assertThat(u.getEmailVerifiedAt()).isNotNull();
        assertThat(u.getVerifyTokenHash()).isNull();
        assertThat(u.getCustomer().getStatus()).isEqualTo(CustomerStatus.ACTIVE);

        UserAccount old = pending(Instant.now().minusSeconds(1));
        when(users.findByVerifyTokenHash(RegistrationService.hash("old"))).thenReturn(Optional.of(old));
        assertThat(service.verify("old")).isFalse();
        assertThat(old.getEmailVerifiedAt()).isNull();
        assertThat(service.verify(null)).isFalse();
    }

    @Test
    void resendIgnoresVerifiedOrUnknownEmail() {
        when(users.findByEmailIgnoreCase("ok@mail.test")).thenReturn(Optional.of(new UserAccount()));
        when(users.findByEmailIgnoreCase("none@mail.test")).thenReturn(Optional.empty());
        service.resend("ok@mail.test");
        service.resend("none@mail.test");
        verifyNoInteractions(events);

        UserAccount u = pending(Instant.now());
        u.setEmail("p@mail.test");
        when(users.findByEmailIgnoreCase("p@mail.test")).thenReturn(Optional.of(u));
        service.resend("p@mail.test");
        verify(events).publishEvent(any(VerifyEmail.class));
    }

    private static UserAccount pending(Instant expires) {
        Customer c = new Customer();
        c.setStatus(CustomerStatus.PENDING);
        UserAccount u = new UserAccount();
        u.setCustomer(c);
        u.setEmailVerifiedAt(null);
        u.setVerifyTokenHash("x");
        u.setVerifyExpiresAt(expires);
        return u;
    }
}
