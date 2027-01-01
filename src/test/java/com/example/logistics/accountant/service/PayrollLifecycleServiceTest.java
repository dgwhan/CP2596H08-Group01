package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.PayPolicyRepository;
import com.example.logistics.accountant.repository.PayrollActivityRepository;
import com.example.logistics.accountant.repository.PayrollLineRepository;
import com.example.logistics.accountant.repository.PayrollPeriodRepository;
import com.example.logistics.accountant.repository.StaffPayrollRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.PayrollPeriod;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.PayrollStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PayrollLifecycleServiceTest {
    private final PayrollPeriodRepository periods = mock(PayrollPeriodRepository.class);
    private final PayrollLineRepository lines = mock(PayrollLineRepository.class);
    private final StaffPayrollRepository staff = mock(StaffPayrollRepository.class);
    private final PayPolicyRepository policies = mock(PayPolicyRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final PayrollActivityRepository activity = mock(PayrollActivityRepository.class);
    private final EntityManager em = mock(EntityManager.class);
    private final PayrollCalculationService calculation = mock(PayrollCalculationService.class);
    private final PayrollAccessGuard access = mock(PayrollAccessGuard.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-02-05T04:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    private final PayrollLifecycleService service = new PayrollLifecycleService(periods, lines, staff, policies,
            users, audit, activity, em, calculation, access, clock);

    @Test
    void closesWithoutWaitingForTheFollowingMonth() {
        PayrollPeriod period = period();
        PayrollLifecycleService earlyService = new PayrollLifecycleService(periods, lines, staff, policies,
                users, audit, activity, em, calculation, access,
                Clock.fixed(Instant.parse("2026-02-04T10:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")));
        when(access.requireAccountant("acct@example.com")).thenReturn(new UserAccount());
        when(em.find(PayrollPeriod.class, 3L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(period);
        period.setCalculatedAt(Instant.parse("2026-02-04T00:00:00Z"));
        PayrollLine line = new PayrollLine();
        line.setNetPay(BigDecimal.ONE);
        when(calculation.refresh(3L)).thenReturn(List.of());
        when(lines.findAllDetailsByPeriodId(3L)).thenReturn(List.of(line));

        earlyService.close(3L, "acct@example.com");
        assertEquals(PayrollStatus.CLOSED, period.getStatus());
    }

    @Test
    void closesZeroValuePeriodDirectlyAsPaid() {
        PayrollPeriod period = period();
        period.setCalculatedAt(Instant.parse("2026-02-05T00:00:00Z"));
        PayrollLine zero = new PayrollLine();
        zero.setNetPay(BigDecimal.ZERO);
        when(access.requireAccountant("acct@example.com")).thenReturn(new UserAccount());
        when(em.find(PayrollPeriod.class, 3L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(period);
        when(calculation.refresh(3L)).thenReturn(List.of());
        when(lines.findAllDetailsByPeriodId(3L)).thenReturn(List.of(zero));

        service.close(3L, "acct@example.com");

        assertEquals(PayrollStatus.PAID, period.getStatus());
        assertEquals(LocalDate.of(2026, 2, 5), period.getClosedAt().atZone(clock.getZone()).toLocalDate());
    }

    private static PayrollPeriod period() {
        PayrollPeriod period = new PayrollPeriod();
        period.setId(3L);
        period.setFromDate(LocalDate.of(2026, 1, 1));
        period.setToDate(LocalDate.of(2026, 1, 31));
        period.setStatus(PayrollStatus.DRAFT);
        return period;
    }
}
