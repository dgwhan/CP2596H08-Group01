package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.PayrollPeriodForm;
import com.example.logistics.accountant.dto.PayrollPeriodDetail;
import com.example.logistics.accountant.dto.PayrollLineDetail;
import com.example.logistics.accountant.dto.PayrollPeriodRow;
import com.example.logistics.accountant.repository.PayPolicyRepository;
import com.example.logistics.accountant.repository.PayrollPeriodRepository;
import com.example.logistics.accountant.repository.PayrollLineRepository;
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
import com.example.logistics.entities.enums.ItemType;
import com.example.logistics.accountant.repository.PayrollPeriodTotals;
import com.example.logistics.accountant.repository.PayrollLineActivityCounts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PayrollPeriodService {
    private final PayrollPeriodRepository periods;
    private final PayrollLineRepository lines;
    private final StaffPayrollRepository staffProfiles;
    private final PayPolicyRepository policies;
    private final UserAccountRepository users;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<PayrollPeriod> list() {
        return periods.findAllByOrderByFromDateDescIdDesc();
    }

    @Transactional(readOnly = true)
    public List<PayrollPeriodRow> listRows() {
        Map<Long, PayrollPeriodTotals> totals = lines.findPeriodTotals().stream()
                .collect(Collectors.toMap(PayrollPeriodTotals::getPeriodId, row -> row));
        return periods.findAllByOrderByFromDateDescIdDesc().stream()
                .map(period -> {
                    PayrollPeriodTotals total = totals.get(period.getId());
                    return new PayrollPeriodRow(period,
                            total == null ? 0 : total.getStaffCount(),
                            total == null ? BigDecimal.ZERO : total.getTotalNetPay());
                }).toList();
    }

    @Transactional(readOnly = true)
    public PayrollPeriodDetail detail(Long periodId) {
        PayrollPeriod period = periods.findById(periodId)
                .orElseThrow(() -> new IllegalArgumentException("Payroll period not found."));
        List<PayrollLine> payrollLines = lines.findAllDetailsByPeriodId(periodId);
        Map<Long, PayrollLineActivityCounts> counts = lines.findActivityCounts(periodId, ItemType.ORDER, ItemType.TRIP)
                .stream().collect(Collectors.toMap(PayrollLineActivityCounts::getLineId, row -> row));
        List<PayrollLineDetail> lineDetails = payrollLines.stream()
                .map(line -> {
                    PayrollLineActivityCounts count = counts.get(line.getId());
                    return new PayrollLineDetail(line,
                            count == null || count.getOrderCount() == null ? 0 : count.getOrderCount(),
                            count == null || count.getTripCount() == null ? 0 : count.getTripCount());
                }).toList();
        BigDecimal totalNetPay = payrollLines.stream().map(PayrollLine::getNetPay)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PayrollPeriodDetail(period, lineDetails, totalNetPay);
    }

    @Transactional(readOnly = true)
    public List<StaffProfile> candidates() {
        return staffProfiles.findPayrollCandidates(UserStatus.ACTIVE,
                List.of(StaffType.DRIVER, StaffType.DELIVERY));
    }

    @Transactional(readOnly = true)
    public java.util.Set<StaffType> staffTypesWithPolicies() {
        return policies.findStaffTypesWithPolicies().stream()
                .filter(type -> type == StaffType.DRIVER || type == StaffType.DELIVERY)
                .collect(java.util.stream.Collectors.toSet());
    }

    @Transactional
    public PayrollPeriod open(PayrollPeriodForm form, String loginEmail) {
        if (form.getFromDate() == null || form.getToDate() == null || form.getToDate().isBefore(form.getFromDate())) {
            throw new IllegalArgumentException("Enter a valid period date range.");
        }
        if (form.getPeriodType() == null || form.getStaffIds() == null || form.getStaffIds().isEmpty()) {
            throw new IllegalArgumentException("Choose a period type and at least one staff member.");
        }
        List<Long> ids = form.getStaffIds().stream().distinct().toList();
        List<StaffProfile> selected = staffProfiles.findAllById(ids);
        if (selected.size() != ids.size()) throw new IllegalArgumentException("One or more selected staff members no longer exist.");
        selected.forEach(s -> {
            if (s.getUser() == null || s.getUser().getStatus() != UserStatus.ACTIVE
                    || (s.getStaffType() != StaffType.DRIVER && s.getStaffType() != StaffType.DELIVERY)) {
                throw new IllegalArgumentException("Only active Driver and Shipper staff can be included in payroll.");
            }
            List<PayPolicy> covering = policies.findCovering(s.getStaffType(), form.getFromDate(), form.getToDate());
            if (covering.size() != 1) {
                throw new IllegalArgumentException("No single " + s.getStaffType() + " policy covers the selected dates for "
                        + s.getUser().getEmail() + ". Create or adjust the policy dates before opening this period.");
            }
            if (periods.hasOverlappingPeriodForStaff(s.getId(), form.getFromDate(), form.getToDate(), PayrollStatus.CANCELLED)) {
                throw new IllegalArgumentException("The period overlaps another non-cancelled payroll period for "
                        + s.getUser().getEmail() + ".");
            }
        });

        UserAccount actor = users.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new IllegalStateException("Could not identify the signed-in user."));
        if (!"ACCOUNTANT".equals(actor.getRole().getCode())) throw new IllegalStateException("Only an Accountant can open payroll periods.");

        PayrollPeriod period = new PayrollPeriod();
        period.setPeriodType(form.getPeriodType().name());
        period.setFromDate(form.getFromDate());
        period.setToDate(form.getToDate());
        period.setStatus(PayrollStatus.DRAFT);
        period.setCreatedBy(actor);
        period = periods.saveAndFlush(period);

        List<PayrollLine> roster = new ArrayList<>();
        for (StaffProfile staff : selected) {
            PayPolicy policy = policies.findCovering(staff.getStaffType(), form.getFromDate(), form.getToDate()).getFirst();
            PayrollLine line = new PayrollLine();
            line.setPeriod(period);
            line.setStaff(staff);
            line.setPayPolicy(policy);
            line.setOrderAmount(BigDecimal.ZERO);
            line.setTripAmount(BigDecimal.ZERO);
            line.setBonusAmount(BigDecimal.ZERO);
            line.setAllowanceAmount(BigDecimal.ZERO);
            line.setPenaltyAmount(BigDecimal.ZERO);
            line.setCodDebtDeduct(BigDecimal.ZERO);
            line.setNetPay(BigDecimal.ZERO);
            roster.add(line);
        }
        // Flush lines now so the selected staff and policy are locked to this draft period.
        lines.saveAll(roster);
        lines.flush();

        Map<String, Object> value = new LinkedHashMap<>();
        value.put("periodType", period.getPeriodType());
        value.put("fromDate", period.getFromDate());
        value.put("toDate", period.getToDate());
        value.put("staffIds", ids);
        audit.record(actor, "PAYROLL_PERIOD", period.getId(), "OPEN", null, value);
        return period;
    }
}
