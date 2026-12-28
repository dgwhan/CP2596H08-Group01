package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.ConfirmDebtCommand;
import com.example.logistics.accountant.dto.DebtPaymentCommand;
import com.example.logistics.accountant.exception.CodDebtException;
import com.example.logistics.accountant.repository.StaffCodDebtPaymentRepository;
import com.example.logistics.accountant.repository.StaffCodDebtRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.StaffCodDebt;
import com.example.logistics.entities.StaffCodDebtPayment;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.DebtStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CodDebtServiceTest {
    @Mock private StaffCodDebtRepository debts;
    @Mock private StaffCodDebtPaymentRepository payments;
    @Mock private UserAccountRepository users;
    @Mock private AuditService audit;
    @InjectMocks private CodDebtService service;

    @Test
    void confirmsPendingDebtOnceAndRequiresDecisionNumberAndDate() {
        StaffCodDebt debt = debt();
        when(debts.findWithLockById(7L)).thenReturn(Optional.of(debt));
        when(users.findByEmailIgnoreCase("acct@example.com")).thenReturn(Optional.of(new UserAccount()));
        var date = LocalDate.now();

        assertThrows(CodDebtException.class, () -> service.confirm(new ConfirmDebtCommand(7L, "  ", date), "acct@example.com"));
        assertThrows(CodDebtException.class, () -> service.confirm(new ConfirmDebtCommand(7L, "DEC-7", null), "acct@example.com"));
        service.confirm(new ConfirmDebtCommand(7L, " DEC-7 ", date), "acct@example.com");
        assertEquals(DebtStatus.CONFIRMED, debt.getStatus());
        assertEquals("DEC-7", debt.getDecisionNo());
        assertEquals(date, debt.getDecisionDate());
        assertThrows(CodDebtException.class, () -> service.confirm(new ConfirmDebtCommand(7L, "DEC-7", date), "acct@example.com"));
    }

    @Test
    void recordsPartialThenFinalPaymentAndSettlesDebt() {
        StaffCodDebt debt = debt();
        when(debts.findWithLockById(7L)).thenReturn(Optional.of(debt));
        when(users.findByEmailIgnoreCase("acct@example.com")).thenReturn(Optional.of(new UserAccount()));

        service.recordPayment(new DebtPaymentCommand(7L, new BigDecimal("30.00"), "first"), "acct@example.com");
        assertEquals(new BigDecimal("70.00"), debt.getRemaining());
        assertEquals(DebtStatus.PENDING_CONFIRM, debt.getStatus());
        service.recordPayment(new DebtPaymentCommand(7L, new BigDecimal("70.00"), "final"), "acct@example.com");
        assertEquals(0, BigDecimal.ZERO.compareTo(debt.getRemaining()));
        assertEquals(DebtStatus.SETTLED, debt.getStatus());
        verify(payments, org.mockito.Mockito.times(2)).save(any(StaffCodDebtPayment.class));
        assertThrows(CodDebtException.class, () -> service.recordPayment(
                new DebtPaymentCommand(7L, BigDecimal.ONE, null), "acct@example.com"));
    }

    @Test
    void rejectsPaymentAboveRemainingAndDoesNotSaveIt() {
        StaffCodDebt debt = debt();
        when(debts.findWithLockById(7L)).thenReturn(Optional.of(debt));
        assertThrows(CodDebtException.class, () -> service.recordPayment(
                new DebtPaymentCommand(7L, new BigDecimal("100.01"), null), "acct@example.com"));
        verify(payments, never()).save(any());
    }

    private static StaffCodDebt debt() {
        StaffCodDebt debt = new StaffCodDebt();
        debt.setId(7L);
        debt.setStatus(DebtStatus.PENDING_CONFIRM);
        debt.setAmount(new BigDecimal("100.00"));
        debt.setRemaining(new BigDecimal("100.00"));
        debt.setCreatedAt(java.time.Instant.now());
        return debt;
    }
}
