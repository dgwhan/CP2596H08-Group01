package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.BankAccount;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.sender.repository.BankAccountRepository;
import com.example.logistics.sender.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SenderBankAccountTest {
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final BankAccountRepository bankAccounts = mock(BankAccountRepository.class);
    private final SenderService service = new SenderService(
            customers, users, audit, mock(PriceTableRepository.class), bankAccounts);
    private final Customer customer = new Customer();
    private final BankAccount current = new BankAccount();
    private final LocalDate since = LocalDate.now().minusMonths(2);

    @BeforeEach
    void setUp() {
        customer.setId(21L);
        current.setBankName("VCB");
        current.setAccountNumber("111111");
        current.setAccountHolder("LE CHAU");
        current.setDefault(true);
        current.setEffectiveFrom(since);
        customer.setBankAccount(current);
        when(customers.findByLoginEmail("me@test")).thenReturn(Optional.of(customer));
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(new UserAccount()));
        when(bankAccounts.findByCustomerId(21L)).thenReturn(List.of(current));
    }

    @Test
    void newAccountAppliesRightAwayIsLoggedAndOldOneIsKept() {
        service.updateBankAccount("me@test", "ACB", "222222", "LE CHAU");

        BankAccount now = customer.getBankAccount();
        verify(bankAccounts).save(now);
        assertThat(now).isNotSameAs(current);
        assertThat(now.isDefault()).isTrue();
        assertThat(now.getEffectiveFrom()).isEqualTo(LocalDate.now());
        assertThat(current.isDefault()).isFalse();
        assertThat(current.isActive()).isTrue();
        verify(audit).record(any(), eq("CUSTOMER"), eq(21L), eq("UPDATE_BANK_ACCOUNT"),
                eq(Map.of("bankName", "VCB", "accountNumber", "111111", "accountHolder", "LE CHAU")),
                eq(Map.of("bankName", "ACB", "accountNumber", "222222", "accountHolder", "LE CHAU")));
    }

    @Test
    void correctingHolderOfCurrentAccountKeepsItsEffectiveDate() {
        service.updateBankAccount("me@test", "vcb", "111111", "NEW");

        assertThat(customer.getBankAccount()).isSameAs(current);
        assertThat(current.getAccountHolder()).isEqualTo("NEW");
        assertThat(current.isDefault()).isTrue();
        assertThat(current.getEffectiveFrom()).isEqualTo(since);
    }

    @Test
    void firstAccountHasNoPreviousValue() {
        customer.setBankAccount(null);
        when(bankAccounts.findByCustomerId(21L)).thenReturn(List.of());

        service.updateBankAccount("me@test", "ACB", "222222", "LE CHAU");

        assertThat(customer.getBankAccount().getAccountNumber()).isEqualTo("222222");
        verify(audit).record(any(), any(), any(), any(), isNull(), any());
    }

    @Test
    void badAccountNumberChangesNothing() {
        assertThatThrownBy(() -> service.updateBankAccount("me@test", "ACB", "12-34", "LE CHAU"))
                .hasMessageContaining("digits");
        verifyNoInteractions(bankAccounts, audit);
    }
}
