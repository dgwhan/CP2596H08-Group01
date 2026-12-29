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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PayrollPaymentService {
    private final EntityManager em;
    private final PayrollLineRepository lines;
    private final PayrollAccessGuard access;
    private final AuditService audit;
    private final Clock payrollClock;

    /** Records one full-line cash or bank payment; payroll lines cannot be partially paid. */
    @Transactional
    public void payLine(Long periodId, Long lineId, PayLineRequest request, String loginEmail) {
        UserAccount actor = access.requireAccountant(loginEmail);
        PayrollPeriod period = em.find(PayrollPeriod.class, periodId, LockModeType.PESSIMISTIC_WRITE);
        if (period == null) throw new PayrollException("PERIOD_NOT_FOUND", "Payroll period not found.");
        if (period.getStatus() != PayrollStatus.CLOSED) {
            throw new PayrollException("PERIOD_NOT_CLOSED", "Only lines of a closed payroll period can be paid.");
        }
        PayrollLine line = lines.findById(lineId).filter(found -> found.getPeriod().getId().equals(periodId))
                .orElseThrow(() -> new PayrollException("LINE_NOT_FOUND", "Payroll line not found in this period."));
        if (line.getPaidAt() != null) throw new PayrollException("ALREADY_PAID", "This line has already been paid.");
        if (line.getNetPay().signum() == 0) throw new PayrollException("ZERO_LINE", "A zero-value payroll line does not need payment confirmation.");

        LocalDate paidDate = request.paidDate();
        if (paidDate == null || paidDate.isAfter(LocalDate.now(payrollClock))) {
            throw new PayrollException("INVALID_PAYMENT_DATE", "Choose a payment date that is not in the future.");
        }
        String method = request.method();
        if (!"CASH".equals(method) && !"BANK_TRANSFER".equals(method)) {
            throw new PayrollException("INVALID_PAYMENT_METHOD", "Choose a payment method.");
        }
        String reference = request.reference().trim();
        if (reference.isEmpty() || reference.length() > 50) {
            throw new PayrollException("INVALID_PAYMENT_REFERENCE", "Enter a reference of 1 to 50 characters.");
        }

        line.setPaidAt(paidDate.atStartOfDay(payrollClock.getZone()).toInstant());
        line.setPaymentMethod(method);
        line.setPaymentRef(reference);
        audit.record(actor, "PAYROLL_LINE", lineId, "PAY", null,
                Map.of("paidDate", paidDate.toString(), "method", method, "reference", reference));
        if (lines.findAllDetailsByPeriodId(periodId).stream()
                .allMatch(item -> item.getNetPay().signum() == 0 || item.getPaidAt() != null)) {
            period.setStatus(PayrollStatus.PAID);
            audit.record(actor, "PAYROLL_PERIOD", periodId, "PAID",
                    Map.of("status", PayrollStatus.CLOSED), Map.of("status", PayrollStatus.PAID));
        }
    }
}
