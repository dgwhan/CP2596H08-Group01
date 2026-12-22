package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.*;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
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
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PayrollCalculationService {
    private final EntityManager em;
    private final PayrollLineRepository lines;
    private final PayrollLineItemRepository items;
    private final PayrollActivityRepository activity;
    private final PayPolicyRepository policies;
    private final UserAccountRepository users;
    private final AuditService audit;

    /** Calculates, or recalculates, every line of a draft period. */
    @Transactional
    public void calculate(Long periodId, String loginEmail) {
        UserAccount actor = users.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new IllegalStateException("Could not identify the signed-in user."));
        if (!"ACCOUNTANT".equals(actor.getRole().getCode())) {
            throw new IllegalStateException("Only an Accountant can calculate payroll.");
        }
        PayrollPeriod period = em.find(PayrollPeriod.class, periodId, LockModeType.PESSIMISTIC_WRITE);
        if (period == null) throw new IllegalArgumentException("Payroll period not found.");
        if (period.getStatus() != PayrollStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft payroll period can be calculated.");
        }
        if (period.getStaffType() == null) {
            throw new IllegalArgumentException("This payroll period has no staff group.");
        }

        LocalDate from = period.getFromDate();
        LocalDate to = period.getToDate();
        List<PayPolicy> periodPolicies = policies.findIntersecting(period.getStaffType(), from, to);
        items.deleteByPeriodId(periodId);

        BigDecimal total = BigDecimal.ZERO;
        for (PayrollLine line : lines.findAllDetailsByPeriodId(periodId)) {
            Long staffId = line.getStaff().getId();
            PayrollCalculator.Result result = PayrollCalculator.calculate(periodPolicies, to,
                    activity.deliveredOrders(staffId, from, to),
                    activity.completedTrips(staffId, from, to),
                    activity.faultyFailures(staffId, from, to));

            line.setPayPolicy(periodPolicies.getLast());
            line.setOrderAmount(result.orderAmount());
            line.setTripAmount(result.tripAmount());
            line.setBonusAmount(result.bonusAmount());
            line.setAllowanceAmount(result.allowanceAmount());
            line.setPenaltyAmount(result.penaltyAmount());
            // TODO: stays zero until the COD API exists.
            line.setCodDebtDeduct(BigDecimal.ZERO);
            line.setNetPay(result.netPay().add(activity.adjustmentTotal(line.getId())));
            total = total.add(line.getNetPay());

            items.saveAll(result.items().stream().map(source -> toEntity(line, source)).toList());
        }
        period.setCalculatedAt(Instant.now());
        audit.record(actor, "PAYROLL_PERIOD", periodId, "CALCULATE", null, Map.of("totalNetPay", total));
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