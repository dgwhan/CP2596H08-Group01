package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.PayLineRequest;
import com.example.logistics.accountant.repository.PayrollLineRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.PayrollPeriod;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.PayrollStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayrollPaymentServiceTest {
    @Mock EntityManager em;
    @Mock PayrollLineRepository lines;
    @Mock PayrollAccessGuard access;
    @Mock AuditService audit;
    @InjectMocks PayrollPaymentService service;

    @Test
    void recordsFullLinePaymentAndMovesPeriodToPaid() {
        Clock clock = Clock.fixed(Instant.parse("2026-02-05T10:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        service = new PayrollPaymentService(em, lines, access, audit, clock);
        PayrollPeriod period = period(PayrollStatus.CLOSED);
        PayrollLine line = line(period, "125.00");
        when(access.requireAccountant("accountant@example.com")).thenReturn(new UserAccount());
        when(em.find(PayrollPeriod.class, 7L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(period);
        when(lines.findById(9L)).thenReturn(Optional.of(line));
        when(lines.findAllDetailsByPeriodId(7L)).thenReturn(List.of(line));

        service.payLine(7L, 9L, new PayLineRequest(LocalDate.of(2026, 2, 5), "CASH", "receipt-1"),
                "accountant@example.com");

        assertEquals(PayrollStatus.PAID, period.getStatus());
        assertEquals("CASH", line.getPaymentMethod());
        assertEquals("receipt-1", line.getPaymentRef());
        assertEquals(LocalDate.of(2026, 2, 5), line.getPaidAt().atZone(clock.getZone()).toLocalDate());
    }

    @Test
    void rejectsDuplicateAndZeroValuePaymentConfirmation() {
        when(access.requireAccountant("accountant@example.com")).thenReturn(new UserAccount());
        PayrollPeriod period = period(PayrollStatus.CLOSED);
        PayrollLine paid = line(period, "50");
        paid.setPaidAt(Instant.parse("2026-02-04T00:00:00Z"));
        when(em.find(PayrollPeriod.class, 7L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(period);
        when(lines.findById(9L)).thenReturn(Optional.of(paid));
        assertThrows(PayrollException.class, () -> service.payLine(7L, 9L,
                new PayLineRequest(LocalDate.of(2026, 2, 5), "CASH", "receipt-2"), "accountant@example.com"));

        PayrollLine zero = line(period, "0");
        when(lines.findById(10L)).thenReturn(Optional.of(zero));
        assertThrows(PayrollException.class, () -> service.payLine(7L, 10L,
                new PayLineRequest(LocalDate.of(2026, 2, 5), "CASH", "receipt-3"), "accountant@example.com"));
    }

    private static PayrollPeriod period(PayrollStatus status) {
        PayrollPeriod period = new PayrollPeriod();
        period.setId(7L);
        period.setStatus(status);
        return period;
    }

    private static PayrollLine line(PayrollPeriod period, String amount) {
        PayrollLine line = new PayrollLine();
        line.setId(9L);
        line.setPeriod(period);
        line.setNetPay(new BigDecimal(amount));
        return line;
    }
}
