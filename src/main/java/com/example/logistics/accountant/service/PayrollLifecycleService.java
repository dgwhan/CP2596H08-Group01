package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.PayrollMissingWork;
import com.example.logistics.accountant.dto.PayrollPeriodForm;
import com.example.logistics.accountant.repository.PayPolicyRepository;
import com.example.logistics.accountant.repository.PayrollActivityRepository;
import com.example.logistics.accountant.repository.PayrollLineRepository;
import com.example.logistics.accountant.repository.PayrollPeriodRepository;
import com.example.logistics.accountant.repository.StaffPayrollRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.PayPolicy;
import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.PayrollPeriod;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.PayrollStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.entities.enums.UserStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PayrollLifecycleService {
    private final PayrollPeriodRepository periods;
    private final PayrollLineRepository lines;
    private final StaffPayrollRepository staffProfiles;
    private final PayPolicyRepository policies;
    private final UserAccountRepository users;
    private final AuditService audit;
    private final PayrollActivityRepository activity;
    private final EntityManager em;
    private final PayrollCalculationService calculation;
    private final PayrollAccessGuard access;
    private final Clock payrollClock;

    /** Creates the current month draft once per configured group; cancelled periods need manual reopen. */
    @Transactional
    public void ensureCurrentMonthPeriods(String loginEmail) {
        access.requireAccountant(loginEmail);
        YearMonth month = YearMonth.now(payrollClock);
        for (StaffType type : List.of(StaffType.DRIVER, StaffType.DELIVERY)) {
            LocalDate start = month.atDay(1);
            if (periods.findByFromDateAndStaffType(start, type).isPresent()
                    || policies.findFirstByStaffTypeOrderByEffectiveFromDescIdDesc(type).isEmpty()) continue;
            PayrollPeriodForm form = new PayrollPeriodForm();
            form.setMonth(month.toString());
            form.setStaffType(type);
            open(form, loginEmail);
        }
    }

    @Transactional
    public void cancel(Long periodId, String loginEmail) {
        UserAccount actor = access.requireAccountant(loginEmail);
        PayrollPeriod period = lockPeriod(periodId);
        if (period.getStatus() != PayrollStatus.DRAFT) {
            throw new PayrollException("PERIOD_NOT_DRAFT", "Only a draft payroll period can be cancelled.");
        }
        period.setStatus(PayrollStatus.CANCELLED);
        audit.record(actor, "PAYROLL_PERIOD", periodId, "CANCEL",
                Map.of("status", PayrollStatus.DRAFT), Map.of("status", PayrollStatus.CANCELLED));
    }

    @Transactional
    public void close(Long periodId, String loginEmail) {
        UserAccount actor = access.requireAccountant(loginEmail);
        PayrollPeriod period = lockPeriod(periodId);
        if (period.getStatus() != PayrollStatus.DRAFT) {
            throw new PayrollException("PERIOD_NOT_DRAFT", "Only a draft payroll period can be closed.");
        }
        LocalDate allowedFrom = period.getFromDate().plusMonths(1).withDayOfMonth(5);
        if (LocalDate.now(payrollClock).isBefore(allowedFrom)) {
            throw new PayrollException("CLOSE_TOO_EARLY", "A payroll period can only be closed from the 5th of the following month.");
        }
        List<PayrollMissingWork> missing = calculation.refresh(periodId);
        if (!missing.isEmpty()) {
            throw new PayrollException("MISSING_POLICY_WORK", "Add policies for all listed work dates before closing this payroll period.");
        }
        if (period.getCalculatedAt() == null) {
            throw new PayrollException("NOT_CALCULATED", "Payroll could not be calculated for this period.");
        }
        List<PayrollLine> roster = lines.findAllDetailsByPeriodId(periodId);
        if (roster.stream().anyMatch(line -> line.getNetPay().signum() < 0)) {
            throw new PayrollException("NEGATIVE_NET_PAY", "A payroll period cannot be closed while a staff net pay is negative.");
        }
        period.setClosedAt(Instant.now(payrollClock));
        if (roster.stream().allMatch(line -> line.getNetPay().signum() == 0)) {
            period.setStatus(PayrollStatus.PAID);
            audit.record(actor, "PAYROLL_PERIOD", periodId, "CLOSE_ZERO_PAY",
                    Map.of("status", PayrollStatus.DRAFT), Map.of("status", PayrollStatus.PAID));
            return;
        }
        period.setStatus(PayrollStatus.CLOSED);
        audit.record(actor, "PAYROLL_PERIOD", periodId, "CLOSE",
                Map.of("status", PayrollStatus.DRAFT), Map.of("status", PayrollStatus.CLOSED));
    }

    @Transactional
    public PayrollPeriod open(PayrollPeriodForm form, String loginEmail) {
        UserAccount actor = access.requireAccountant(loginEmail);
        if (form.getMonth() == null || form.getStaffType() == null) {
            throw new PayrollException("PERIOD_INPUT_REQUIRED", "Choose a payroll month and staff group.");
        }
        StaffType staffType = form.getStaffType();
        if (staffType != StaffType.DRIVER && staffType != StaffType.DELIVERY) {
            throw new PayrollException("INVALID_STAFF_GROUP", "Payroll periods can only be opened for Driver or Shipper groups.");
        }
        YearMonth month;
        try {
            month = YearMonth.parse(form.getMonth());
        } catch (RuntimeException ex) {
            throw new PayrollException("INVALID_MONTH", "Choose a valid payroll month.");
        }
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        PayrollPeriod existing = periods.findByFromDateAndStaffType(from, staffType).orElse(null);
        List<Long> workedIds = activity.activeStaffIds(from, to);
        List<StaffProfile> staff = staffProfiles.findPayrollCandidates(UserStatus.ACTIVE, List.of(staffType), to,
                to.plusDays(1).atStartOfDay(payrollClock.getZone()).toInstant(),
                workedIds.isEmpty() ? List.of(-1L) : workedIds);
        List<PayPolicy> periodPolicies = policies.findIntersecting(staffType, from, to);
        PayPolicy fallbackPolicy = policies.findFirstByStaffTypeOrderByEffectiveFromDescIdDesc(staffType)
                .orElseThrow(() -> new PayrollException("POLICY_REQUIRED", "Create at least one policy for this staff group before opening a payroll period."));
        for (StaffProfile profile : staff) {
            if (periods.hasOverlappingPeriodForStaff(profile.getId(), from, to, PayrollStatus.CANCELLED)) {
                throw new PayrollException("STAFF_PERIOD_OVERLAP", "The period overlaps another non-cancelled payroll period for "
                        + profile.getUser().getEmail() + ".");
            }
        }
        if (existing != null) {
            if (existing.getStatus() != PayrollStatus.CANCELLED) {
                throw new PayrollException("PERIOD_EXISTS", "A payroll period already exists for this group and month.");
            }
            existing.setStatus(PayrollStatus.DRAFT);
            calculation.refresh(existing.getId());
            audit.record(actor, "PAYROLL_PERIOD", existing.getId(), "REOPEN",
                    Map.of("status", PayrollStatus.CANCELLED), Map.of("status", PayrollStatus.DRAFT));
            return existing;
        }
        PayrollPeriod period = new PayrollPeriod();
        period.setPeriodType(PayrollPeriodForm.PeriodType.MONTHLY.name());
        period.setFromDate(from);
        period.setToDate(to);
        period.setPayDate(month.plusMonths(1).atDay(10));
        period.setStaffType(staffType);
        period.setStatus(PayrollStatus.DRAFT);
        period.setCreatedBy(actor);
        period = periods.saveAndFlush(period);
        PayrollPeriod persistedPeriod = period;
        PayPolicy linePolicy = periodPolicies.isEmpty() ? fallbackPolicy : periodPolicies.getFirst();
        List<PayrollLine> roster = staff.stream().map(profile -> newLine(persistedPeriod, profile, linePolicy)).toList();
        lines.saveAll(roster);
        lines.flush();
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("periodType", period.getPeriodType());
        value.put("fromDate", from);
        value.put("toDate", to);
        value.put("payDate", period.getPayDate());
        value.put("staffType", staffType);
        value.put("staffIds", staff.stream().map(StaffProfile::getId).toList());
        audit.record(actor, "PAYROLL_PERIOD", period.getId(), "OPEN", null, value);
        return period;
    }

    private PayrollPeriod lockPeriod(Long id) {
        PayrollPeriod period = em.find(PayrollPeriod.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (period == null) throw new PayrollException("PERIOD_NOT_FOUND", "Payroll period not found.");
        return period;
    }

    private static PayrollLine newLine(PayrollPeriod period, StaffProfile staff, PayPolicy policy) {
        PayrollLine line = new PayrollLine();
        line.setPeriod(period);
        line.setStaff(staff);
        line.setPayPolicy(policy);
        line.setOrderAmount(BigDecimal.ZERO);
        line.setTripAmount(BigDecimal.ZERO);
        line.setBonusAmount(BigDecimal.ZERO);
        line.setAllowanceAmount(BigDecimal.ZERO);
        line.setPenaltyAmount(BigDecimal.ZERO);
        line.setNetPay(BigDecimal.ZERO);
        return line;
    }
}
