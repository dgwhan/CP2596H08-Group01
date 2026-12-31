package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.*;
import com.example.logistics.accountant.dto.PayrollMissingWork;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.PayrollStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Set;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PayrollCalculationService {
    private final EntityManager em;
    private final PayrollLineRepository lines;
    private final PayrollLineItemRepository items;
    private final PayrollActivityRepository activity;
    private final PayPolicyRepository policies;
    private final StaffPayrollRepository staffProfiles;
    private final PayrollPeriodRepository periods;
    private final Clock payrollClock;

    /** Brings a draft period up to date. Does nothing if it is not a draft or has not started. */
    @Transactional
    public List<PayrollMissingWork> refresh(Long periodId) {
        PayrollPeriod period = em.find(PayrollPeriod.class, periodId, LockModeType.PESSIMISTIC_WRITE);
        if (period == null || period.getStatus() != PayrollStatus.DRAFT || period.getStaffType() == null
                || LocalDate.now(payrollClock).isBefore(period.getFromDate())) {
            return List.of();
        }

        LocalDate from = period.getFromDate();
        LocalDate to = period.getToDate();
        List<PayPolicy> periodPolicies = policies.findIntersecting(period.getStaffType(), from, to);
        addNewDraftStaff(period, periodPolicies);
        items.deleteByPeriodId(periodId);
        List<PayrollMissingWork> missing = new ArrayList<>();
        List<PayrollLine> roster = lines.findAllDetailsByPeriodId(periodId);
        List<Long> staffIds = roster.stream().map(line -> line.getStaff().getId()).distinct().toList();
        List<PayrollActivityRepository.PayrollWorkActivity> work = activity.payrollActivities(staffIds, from, to);
        java.util.Map<Long, List<PayrollActivityRepository.PayrollWorkActivity>> byStaff = work.stream()
                .collect(java.util.stream.Collectors.groupingBy(PayrollActivityRepository.PayrollWorkActivity::staffId));
        java.util.Map<Long, BigDecimal> adjustmentTotals = activity.adjustmentTotals(
                roster.stream().map(PayrollLine::getId).toList());

        for (PayrollLine line : roster) {
            Long staffId = line.getStaff().getId();
            List<PayrollActivityRepository.PayrollWorkActivity> staffWork = byStaff.getOrDefault(staffId, List.of());
            PayrollCalculator.Result result = PayrollCalculator.calculate(new PayrollCalculator.Input(periodPolicies, to,
                    staffWork.stream().filter(item -> "ORDER".equals(item.type()))
                            .map(item -> new PayrollCalculator.DeliveredOrder(item.activityId(), item.workDate(),
                                    item.remote(), item.late())).toList(),
                    staffWork.stream().filter(item -> "TRIP".equals(item.type()))
                            .map(item -> new PayrollCalculator.CompletedTrip(item.activityId(), item.workDate())).toList(),
                    staffWork.stream().filter(item -> "FAILED_ORDER".equals(item.type()))
                            .map(item -> new PayrollCalculator.FaultyFailure(item.activityId(), item.workDate())).toList()));
            result.missingPolicyWork().forEach(unpriced -> missing.add(new PayrollMissingWork(staffId,
                    line.getStaff().getUser().getEmail(), unpriced.activityType(), unpriced.activityId(), unpriced.workDate())));

            if (!periodPolicies.isEmpty()) line.setPayPolicy(periodPolicies.getLast());
            line.setOrderAmount(result.orderAmount());
            line.setTripAmount(result.tripAmount());
            line.setBonusAmount(result.bonusAmount());
            line.setAllowanceAmount(result.allowanceAmount());
            line.setPenaltyAmount(result.penaltyAmount());
            line.setNetPay(result.netPay().add(adjustmentTotals.getOrDefault(line.getId(), BigDecimal.ZERO)));

            items.saveAll(result.items().stream().map(source -> toEntity(line, source)).toList());
        }
        period.setCalculatedAt(Instant.now(payrollClock));
        return List.copyOf(missing);
    }

    private void addNewDraftStaff(PayrollPeriod period, List<PayPolicy> periodPolicies) {
        List<Long> workedIds = activity.activeStaffIds(period.getFromDate(), period.getToDate());
        List<StaffProfile> candidates = staffProfiles.findPayrollCandidates(
                com.example.logistics.entities.enums.UserStatus.ACTIVE, List.of(period.getStaffType()),
                period.getToDate(), period.getToDate().plusDays(1).atStartOfDay(payrollClock.getZone()).toInstant(),
                workedIds.isEmpty() ? List.of(-1L) : workedIds);
        Set<Long> present = lines.findAllDetailsByPeriodId(period.getId()).stream()
                .map(line -> line.getStaff().getId()).collect(java.util.stream.Collectors.toSet());
        PayPolicy fallback = periodPolicies.isEmpty()
                ? policies.findFirstByStaffTypeOrderByEffectiveFromDescIdDesc(period.getStaffType()).orElse(null)
                : periodPolicies.getFirst();
        if (fallback == null) return;
        List<PayrollLine> additions = candidates.stream().filter(staff -> !present.contains(staff.getId()))
                .filter(staff -> !periods.hasOverlappingPeriodForStaff(staff.getId(), period.getFromDate(),
                        period.getToDate(), PayrollStatus.CANCELLED))
                .map(staff -> newLine(period, staff, fallback)).toList();
        lines.saveAll(additions);
        lines.flush();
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

    private PayrollLineItem toEntity(PayrollLine line, PayrollCalculator.Item source) {
        PayrollLineItem item = new PayrollLineItem();
        item.setPayrollLine(line);
        if (source.orderId() != null) item.setOrder(em.getReference(ShipmentOrder.class, source.orderId()));
        if (source.tripId() != null) item.setTrip(em.getReference(Trip.class, source.tripId()));
        item.setPayPolicy(source.policy());
        item.setItemType(source.type());
        item.setAmount(source.amount());
        return item;
    }
}
