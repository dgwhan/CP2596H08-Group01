package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.PayrollAdjustmentView;
import com.example.logistics.accountant.dto.PayrollPeriodForm;
import com.example.logistics.accountant.dto.PayrollPeriodDetail;
import com.example.logistics.accountant.dto.PayrollLineDetail;
import com.example.logistics.accountant.dto.PayrollPeriodRow;
import com.example.logistics.accountant.dto.PayrollPeriodListView;
import com.example.logistics.accountant.repository.PayPolicyRepository;
import com.example.logistics.accountant.repository.PayrollActivityRepository;
import com.example.logistics.accountant.repository.PayrollAdjustmentRepository;
import com.example.logistics.accountant.repository.PayrollPeriodRepository;
import com.example.logistics.accountant.repository.PayrollLineRepository;
import com.example.logistics.accountant.repository.StaffPayrollRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.PayPolicy;
import com.example.logistics.entities.PayrollAdjustment;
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
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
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
    private final PayrollActivityRepository activity;
    private final PayrollAdjustmentRepository adjustments;
    private final EntityManager em;
    private final PayrollCalculationService calculation;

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
                            total == null ? BigDecimal.ZERO : total.getTotalNetPay(),
                            period.getCreatedBy() == null ? null : period.getCreatedBy().getEmail());
                }).toList();
    }

    @Transactional(readOnly = true)
    public PayrollPeriodListView listView(PayrollStatus status, String type) {
        List<PayrollPeriodRow> allRows = listRows();
        List<PayrollPeriodRow> filtered = allRows.stream()
                .filter(row -> status == null || row.period().getStatus() == status)
                .filter(row -> type == null || type.isBlank() || row.period().getPeriodType().equalsIgnoreCase(type))
                .toList();
        BigDecimal netPayTotal = filtered.stream()
                .filter(row -> row.period().getCalculatedAt() != null
                        && row.period().getStatus() != PayrollStatus.CANCELLED)
                .map(PayrollPeriodRow::totalNetPay)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PayrollPeriodListView(filtered, !allRows.isEmpty(), filtered.size(),
                filtered.stream().mapToLong(PayrollPeriodRow::staffCount).sum(),
                filtered.stream().filter(row -> row.period().getCalculatedAt() == null
                        && row.period().getStatus() != PayrollStatus.CANCELLED).count(),
                netPayTotal, staffTypesWithPolicies());
    }

    @Transactional(readOnly = true)
    public PayrollPeriodDetail detail(Long periodId) {
        PayrollPeriod period = periods.findById(periodId)
                .orElseThrow(() -> new IllegalArgumentException("Payroll period not found."));
        List<PayrollLine> payrollLines = lines.findAllDetailsByPeriodId(periodId);
        Map<Long, PayrollLineActivityCounts> counts = lines.findActivityCounts(periodId, ItemType.ORDER, ItemType.TRIP)
                .stream().collect(Collectors.toMap(PayrollLineActivityCounts::getLineId, row -> row));
        List<Long> lineIds = payrollLines.stream().map(PayrollLine::getId).toList();
        DateTimeFormatter periodDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        Map<Long, List<PayrollAdjustmentView>> adjustmentsByLine = lineIds.isEmpty()
                ? Map.of()
                : adjustments.findByPayrollLineIdInOrderByIdAsc(lineIds).stream()
                        .collect(Collectors.groupingBy(
                                adj -> adj.getPayrollLine().getId(),
                                Collectors.mapping(adj -> toAdjustmentView(adj, periodDateFormat), Collectors.toList())));
        List<PayrollLineDetail> lineDetails = payrollLines.stream()
                .map(line -> {
                    PayrollLineActivityCounts count = counts.get(line.getId());
                    List<PayrollAdjustmentView> lineAdjustments = adjustmentsByLine.getOrDefault(line.getId(), List.of());
                    BigDecimal adjustmentTotal = lineAdjustments.stream()
                            .map(PayrollAdjustmentView::amount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    return new PayrollLineDetail(line,
                            count == null || count.getOrderCount() == null ? 0 : count.getOrderCount(),
                            count == null || count.getTripCount() == null ? 0 : count.getTripCount(),
                            adjustmentTotal,
                            lineAdjustments);
                }).toList();
        BigDecimal totalNetPay = payrollLines.stream().map(PayrollLine::getNetPay)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String createdByEmail = period.getCreatedBy() == null ? null : period.getCreatedBy().getEmail();
        return new PayrollPeriodDetail(period, lineDetails, totalNetPay, createdByEmail);
    }

    private static PayrollAdjustmentView toAdjustmentView(PayrollAdjustment adj, DateTimeFormatter fmt) {
        PayrollPeriod source = adj.getSourcePeriod();
        String sourceLabel = source == null
                ? null
                : fmt.format(source.getFromDate()) + " – " + fmt.format(source.getToDate());
        String createdByEmail = adj.getCreatedBy() == null ? null : adj.getCreatedBy().getEmail();
        return new PayrollAdjustmentView(
                adj.getId(),
                adj.getAmount(),
                adj.getReason(),
                source == null ? null : source.getId(),
                sourceLabel,
                createdByEmail);
    }

    @Transactional(readOnly = true)
    public String exportCsv(Long periodId) {
        PayrollPeriodDetail detail = detail(periodId);
        StringBuilder csv = new StringBuilder("\uFEFFStaff,Staff type,Orders,Trips,Order pay,Trip pay,Bonus,Allowance,Penalties,Adjustments,Net pay\r\n");
        boolean calculated = detail.period().getCalculatedAt() != null;
        for (var entry : detail.lines()) {
            PayrollLine line = entry.line();
            csv.append(csvValue(line.getStaff().getUser().getEmail())).append(',')
                    .append(csvValue(line.getStaff().getStaffType().name())).append(',')
                    .append(calculated ? entry.orderCount() : "").append(',')
                    .append(calculated ? entry.tripCount() : "").append(',')
                    .append(calculated ? csvValue(line.getOrderAmount().toPlainString()) : "").append(',')
                    .append(calculated ? csvValue(line.getTripAmount().toPlainString()) : "").append(',')
                    .append(calculated ? csvValue(line.getBonusAmount().toPlainString()) : "").append(',')
                    .append(calculated ? csvValue(line.getAllowanceAmount().toPlainString()) : "").append(',')
                    .append(calculated ? csvValue(line.getPenaltyAmount().toPlainString()) : "").append(',')
                    .append(csvValue(entry.adjustmentTotal().toPlainString())).append(',')
                    .append(calculated ? csvValue(line.getNetPay().toPlainString()) : "").append("\r\n");
        }
        return csv.toString();
    }

    private static String csvValue(String value) {
        String safe = value == null ? "" : value;
        if (!safe.isEmpty() && "=+-@\t".indexOf(safe.charAt(0)) >= 0) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    @Transactional(readOnly = true)
    public java.util.Set<StaffType> staffTypesWithPolicies() {
        return policies.findStaffTypesWithPolicies().stream()
                .filter(type -> type == StaffType.DRIVER || type == StaffType.DELIVERY)
                .collect(java.util.stream.Collectors.toSet());
    }

    // Policies are sorted by effectiveFrom and never overlap.
    // Policies are sorted by effectiveFrom and never overlap.
    private static void requireFullCoverage(List<PayPolicy> sorted, StaffType type,
                                            LocalDate fromDate, LocalDate toDate) {
        List<String> gaps = new ArrayList<>();
        LocalDate next = fromDate;
        for (PayPolicy policy : sorted) {
            if (policy.getEffectiveFrom().isAfter(next)) {
                gaps.add(range(next, policy.getEffectiveFrom().minusDays(1)));
            }
            if (policy.getEffectiveTo() == null) {
                next = toDate.plusDays(1);
                break;
            }
            next = policy.getEffectiveTo().plusDays(1);
        }
        if (!next.isAfter(toDate)) gaps.add(range(next, toDate));
        if (gaps.isEmpty()) return;

        String group = type == StaffType.DRIVER ? "Driver" : "Shipper";
        throw new IllegalArgumentException("Cannot open " + group + " payroll for "
                + fromDate.format(DateTimeFormatter.ofPattern("MM/yyyy")) + ". No pay policy on: "
                + String.join(", ", gaps) + ". Add or extend a policy to cover the whole month.");
    }

    private static String range(LocalDate from, LocalDate to) {
        DateTimeFormatter day = DateTimeFormatter.ofPattern("dd/MM");
        return from.equals(to) ? from.format(day) : from.format(day) + "–" + to.format(day);
    }

    @Transactional
    public void cancel(Long periodId, String loginEmail) {
        UserAccount actor = users.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new IllegalStateException("Could not identify the signed-in user."));
        if (!"ACCOUNTANT".equals(actor.getRole().getCode())) {
            throw new IllegalStateException("Only an Accountant can cancel payroll periods.");
        }
        // Same lock as calculate(), so a period cannot be cancelled while it is being calculated.
        PayrollPeriod period = em.find(PayrollPeriod.class, periodId, LockModeType.PESSIMISTIC_WRITE);
        if (period == null) throw new IllegalArgumentException("Payroll period not found.");
        if (period.getStatus() != PayrollStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft payroll period can be cancelled.");
        }
        period.setStatus(PayrollStatus.CANCELLED);
        audit.record(actor, "PAYROLL_PERIOD", periodId, "CANCEL",
                Map.of("status", PayrollStatus.DRAFT), Map.of("status", PayrollStatus.CANCELLED));
    }

    @Transactional
    public void close(Long periodId, String loginEmail) {
        UserAccount actor = users.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new IllegalStateException("Could not identify the signed-in user."));
        if (!"ACCOUNTANT".equals(actor.getRole().getCode())) {
            throw new IllegalStateException("Only an Accountant can close payroll periods.");
        }
        PayrollPeriod period = em.find(PayrollPeriod.class, periodId, LockModeType.PESSIMISTIC_WRITE);
        if (period == null) throw new IllegalArgumentException("Payroll period not found.");
        if (period.getStatus() != PayrollStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft payroll period can be closed.");
        }
        if (!LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).isAfter(period.getToDate())) {
            throw new IllegalArgumentException("A payroll period can only be closed after it has ended.");
        }
        calculation.refresh(periodId); // final figures before freezing
        if (period.getCalculatedAt() == null) {
            throw new IllegalArgumentException("Payroll could not be calculated for this period.");
        }
        period.setStatus(PayrollStatus.CLOSED);
        period.setClosedAt(Instant.now());
        audit.record(actor, "PAYROLL_PERIOD", periodId, "CLOSE",
                Map.of("status", PayrollStatus.DRAFT), Map.of("status", PayrollStatus.CLOSED));
    }

    @Transactional
    public void payLine(Long periodId, Long lineId, LocalDate paidDate, String method, String reference,
                        String loginEmail) {
        UserAccount actor = users.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new IllegalStateException("Could not identify the signed-in user."));
        if (!"ACCOUNTANT".equals(actor.getRole().getCode())) {
            throw new IllegalStateException("Only an Accountant can confirm payments.");
        }
        // Locking the period keeps two payments from both missing that the other line is now paid.
        PayrollPeriod period = em.find(PayrollPeriod.class, periodId, LockModeType.PESSIMISTIC_WRITE);
        if (period == null) throw new IllegalArgumentException("Payroll period not found.");
        if (period.getStatus() != PayrollStatus.CLOSED) {
            throw new IllegalArgumentException("Only lines of a closed payroll period can be paid.");
        }
        PayrollLine line = lines.findById(lineId)
                .filter(found -> found.getPeriod().getId().equals(periodId))
                .orElseThrow(() -> new IllegalArgumentException("Payroll line not found in this period."));
        if (line.getPaidAt() != null) throw new IllegalArgumentException("This line has already been paid.");

        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        if (paidDate == null || paidDate.isAfter(LocalDate.now(zone))) {
            throw new IllegalArgumentException("Choose a payment date that is not in the future.");
        }
        if (!"CASH".equals(method) && !"BANK_TRANSFER".equals(method)) {
            throw new IllegalArgumentException("Choose a payment method.");
        }
        String ref = reference == null ? "" : reference.trim();
        if (ref.isEmpty() || ref.length() > 50) {
            throw new IllegalArgumentException("Enter a reference of 1 to 50 characters.");
        }

        line.setPaidAt(paidDate.atStartOfDay(zone).toInstant());
        line.setPaymentMethod(method);
        line.setPaymentRef(ref);
        audit.record(actor, "PAYROLL_LINE", lineId, "PAY", null,
                Map.of("paidDate", paidDate.toString(), "method", method, "reference", ref));

        if (lines.findAllDetailsByPeriodId(periodId).stream().allMatch(item -> item.getPaidAt() != null)) {
            period.setStatus(PayrollStatus.PAID);
            audit.record(actor, "PAYROLL_PERIOD", periodId, "PAID",
                    Map.of("status", PayrollStatus.CLOSED), Map.of("status", PayrollStatus.PAID));
        }
    }

    @Transactional
    public PayrollPeriod open(PayrollPeriodForm form, String loginEmail) {
        if (form.getMonth() == null || form.getStaffType() == null) {
            throw new IllegalArgumentException("Choose a payroll month and staff group.");
        }
        if (form.getStaffType() != StaffType.DRIVER && form.getStaffType() != StaffType.DELIVERY) {
            throw new IllegalArgumentException("Payroll periods can only be opened for Driver or Shipper groups.");
        }

        YearMonth payrollMonth;
        try {
            payrollMonth = YearMonth.parse(form.getMonth());
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Choose a valid payroll month.");
        }
        LocalDate fromDate = payrollMonth.atDay(1);
        LocalDate toDate = payrollMonth.atEndOfMonth();
        List<Long> workedIds = activity.activeStaffIds(fromDate, toDate);
        List<StaffProfile> selected = staffProfiles.findPayrollCandidates(
                UserStatus.ACTIVE, List.of(form.getStaffType()), toDate,
                workedIds.isEmpty() ? List.of(-1L) : workedIds);
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("No " + form.getStaffType()
                    + " staff are eligible for this payroll month.");
        }
        List<PayPolicy> periodPolicies = policies.findIntersecting(form.getStaffType(), fromDate, toDate);

        requireFullCoverage(periodPolicies, form.getStaffType(), fromDate, toDate);
        selected.forEach(s -> {
            if (periods.hasOverlappingPeriodForStaff(s.getId(), fromDate, toDate, PayrollStatus.CANCELLED)) {
                throw new IllegalArgumentException("The period overlaps another non-cancelled payroll period for "
                        + s.getUser().getEmail() + ".");
            }
        });

        UserAccount actor = users.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new IllegalStateException("Could not identify the signed-in user."));
        if (!"ACCOUNTANT".equals(actor.getRole().getCode())) throw new IllegalStateException("Only an Accountant can open payroll periods.");

        PayrollPeriod period = new PayrollPeriod();
        period.setPeriodType(PayrollPeriodForm.PeriodType.MONTHLY.name());
        period.setFromDate(fromDate);
        period.setToDate(toDate);
        period.setPayDate(payrollMonth.plusMonths(1).atDay(10));
        period.setStaffType(form.getStaffType());
        period.setStatus(PayrollStatus.DRAFT);
        period.setCreatedBy(actor);
        period = periods.saveAndFlush(period);

        List<PayrollLine> roster = new ArrayList<>();
        for (StaffProfile staff : selected) {
            PayrollLine line = new PayrollLine();
            line.setPeriod(period);
            line.setStaff(staff);
            // Keep the legacy line-level reference until policy attribution moves to each line item.
            line.setPayPolicy(periodPolicies.getFirst());
            line.setOrderAmount(BigDecimal.ZERO);
            line.setTripAmount(BigDecimal.ZERO);
            line.setBonusAmount(BigDecimal.ZERO);
            line.setAllowanceAmount(BigDecimal.ZERO);
            line.setPenaltyAmount(BigDecimal.ZERO);
            // TODO: stays zero until the COD API exists; payroll calculation will then deduct from staff_cod_debt.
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
        value.put("payDate", period.getPayDate());
        value.put("staffType", period.getStaffType());
        value.put("staffIds", selected.stream().map(StaffProfile::getId).toList());
        audit.record(actor, "PAYROLL_PERIOD", period.getId(), "OPEN", null, value);
        return period;
    }
}
