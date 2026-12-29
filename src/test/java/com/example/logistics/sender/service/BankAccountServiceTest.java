package com.example.logistics.sender.service;

import com.example.logistics.entities.BankAccount;
import com.example.logistics.sender.repository.BankAccountRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BankAccountServiceTest {
    private static final LocalDate PERIOD = LocalDate.of(2026, 11, 1);
    private final BankAccountRepository repository = mock(BankAccountRepository.class);
    private final BankAccountService service = new BankAccountService(repository);

    @Test
    void periodIsPaidToTheAccountInEffectWhenItStarted() {
        assertThat(payout(account(1, 10, 1), account(2, 11, 1), account(3, 11, 2))).isEqualTo(2);
    }

    @Test
    void firstAccountIsUsedWhenNoneExistedYet() {
        assertThat(payout(account(2, 11, 20), account(1, 11, 5))).isEqualTo(1);
        when(repository.findByCustomerId(7L)).thenReturn(List.of());
        assertThat(service.payoutAccount(7L, PERIOD)).isEmpty();
    }

    private long payout(BankAccount... accounts) {
        when(repository.findByCustomerId(7L)).thenReturn(List.of(accounts));
        return service.payoutAccount(7L, PERIOD).orElseThrow().getId();
    }

    private static BankAccount account(long id, int month, int day) {
        BankAccount b = new BankAccount();
        b.setId(id);
        b.setEffectiveFrom(LocalDate.of(2026, month, day));
        return b;
    }
}
