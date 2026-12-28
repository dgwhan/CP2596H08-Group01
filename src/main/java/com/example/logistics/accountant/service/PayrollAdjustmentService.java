package com.example.logistics.accountant.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.accountant.repository.PayrollAdjustmentRepository;
import com.example.logistics.accountant.repository.PayrollLineRepository;
import com.example.logistics.accountant.repository.PayrollPeriodRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.PayrollAdjustment;
import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.PayrollPeriod;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.PayrollStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PayrollAdjustmentService {
    private static final int MAX_REASON_LENGTH = 255;

    private final EntityManager em;
    private final PayrollAdjustmentRepository adjustments;
    private final PayrollLineRepository lines;
    private final PayrollPeriodRepository periods;
    private final UserAccountRepository users;
    private final AuditService audit;

    /** Adds a manual +/- adjustment to a draft payroll line, optionally referencing a closed/paid source period. */
    @Transactional
    public void addAdjustment(Long periodId, Long lineId, BigDecimal amount, String reason,
                              Long sourcePeriodId, String loginEmail) {
        UserAccount actor = requireAccountant(loginEmail, "Only an Accountant can add payroll adjustments.");
        PayrollPeriod period = lockDraftPeriod(periodId);
        PayrollLine line = requirePeriodLine(period.getId(), lineId);

        if (amount == null || amount.compareTo(BigDecimal.ZERO) == 0) {
            throw new IllegalArgumentException("Adjustment amount must be non-zero.");
        }
        Forms.number(amount, 12, 2, "Adjustment amount");
        String trimmedReason = reason == null ? "" : reason.trim();
        if (trimmedReason.isEmpty() || trimmedReason.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Reason is required and must be at most 255 characters.");
        }

        PayrollPeriod sourcePeriod = null;
        if (sourcePeriodId != null) {
            if (sourcePeriodId.equals(periodId)) {
                throw new IllegalArgumentException("Source period must be a prior closed or paid period.");
            }
            sourcePeriod = periods.findById(sourcePeriodId)
                    .orElseThrow(() -> new IllegalArgumentException("Selected source period not found."));
            if (sourcePeriod.getStatus() != PayrollStatus.CLOSED && sourcePeriod.getStatus() != PayrollStatus.PAID) {
                throw new IllegalArgumentException("Source period must be closed or paid.");
            }
        }

        PayrollAdjustment adjustment = new PayrollAdjustment();
        adjustment.setPayrollLine(line);
        adjustment.setSourcePeriod(sourcePeriod);
        adjustment.setCreatedBy(actor);
        adjustment.setAmount(amount);
        adjustment.setReason(trimmedReason);
        adjustments.save(adjustment);

        line.setNetPay(line.getNetPay().add(amount));

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("amount", amount);
        details.put("reason", trimmedReason);
        if (sourcePeriod != null) details.put("sourcePeriodId", sourcePeriod.getId());
        audit.record(actor, "PAYROLL_LINE", lineId, "ADD_ADJUSTMENT", null, details);
    }

    /** Deletes a manual adjustment from a draft payroll line and updates net pay. */
    @Transactional
    public void deleteAdjustment(Long periodId, Long lineId, Long adjustmentId, String loginEmail) {
        UserAccount actor = requireAccountant(loginEmail, "Only an Accountant can remove payroll adjustments.");
        PayrollPeriod period = lockDraftPeriod(periodId);
        PayrollLine line = requirePeriodLine(period.getId(), lineId);
        PayrollAdjustment adjustment = adjustments.findByIdAndPayrollLineId(adjustmentId, lineId)
                .orElseThrow(() -> new IllegalArgumentException("Payroll adjustment not found."));

        BigDecimal removedAmount = adjustment.getAmount();
        adjustments.delete(adjustment);
        line.setNetPay(line.getNetPay().subtract(removedAmount));

        audit.record(actor, "PAYROLL_LINE", lineId, "DELETE_ADJUSTMENT",
                Map.of("amount", removedAmount, "reason", adjustment.getReason()), null);
    }

    @Transactional(readOnly = true)
    public List<PayrollPeriod> listClosedSourcePeriods(Long currentPeriodId) {
        return periods.findByStatusInAndIdNotOrderByFromDateDescIdDesc(
                List.of(PayrollStatus.CLOSED, PayrollStatus.PAID), currentPeriodId);
    }

    private UserAccount requireAccountant(String loginEmail, String message) {
        UserAccount actor = users.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new IllegalStateException("Could not identify the signed-in user."));
        if (!"ACCOUNTANT".equals(actor.getRole().getCode())) {
            throw new IllegalStateException(message);
        }
        return actor;
    }

    private PayrollPeriod lockDraftPeriod(Long periodId) {
        PayrollPeriod period = em.find(PayrollPeriod.class, periodId, LockModeType.PESSIMISTIC_WRITE);
        if (period == null) throw new IllegalArgumentException("Payroll period not found.");
        if (period.getStatus() != PayrollStatus.DRAFT) {
            throw new IllegalStateException("Adjustments can only be changed while the period is DRAFT.");
        }
        return period;
    }

    private PayrollLine requirePeriodLine(Long periodId, Long lineId) {
        PayrollLine line = lines.findById(lineId)
                .orElseThrow(() -> new IllegalArgumentException("Payroll line not found."));
        if (!line.getPeriod().getId().equals(periodId)) {
            throw new IllegalArgumentException("Payroll line does not belong to this period.");
        }
        return line;
    }
}

