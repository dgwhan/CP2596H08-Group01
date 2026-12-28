package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.*;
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
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PayrollCalculationService {
    private final EntityManager em;
    private final PayrollLineRepository lines;
    private final PayrollLineItemRepository items;
    private final PayrollActivityRepository activity;
    private final PayPolicyRepository policies;

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    /** Brings a draft period up to date. Does nothing if it is not a draft or has not started. */
    @Transactional
    public void refresh(Long periodId) {
        PayrollPeriod period = em.find(PayrollPeriod.class, periodId, LockModeType.PESSIMISTIC_WRITE);
        if (period == null || period.getStatus() != PayrollStatus.DRAFT || period.getStaffType() == null
                || LocalDate.now(BUSINESS_ZONE).isBefore(period.getFromDate())) {
            return;
        }

        LocalDate from = period.getFromDate();
        LocalDate to = period.getToDate();
        List<PayPolicy> periodPolicies = policies.findIntersecting(period.getStaffType(), from, to);
        items.deleteByPeriodId(periodId);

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

            items.saveAll(result.items().stream().map(source -> toEntity(line, source)).toList());
        }
        period.setCalculatedAt(Instant.now());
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