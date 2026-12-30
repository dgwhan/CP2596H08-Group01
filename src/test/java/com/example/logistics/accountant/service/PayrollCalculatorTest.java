package com.example.logistics.accountant.service;

import com.example.logistics.entities.PayPolicy;
import com.example.logistics.entities.enums.ItemType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PayrollCalculatorTest {
    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate END = LocalDate.of(2026, 1, 31);

    @Test
    void paysHighestBonusTierAndUsesPolicyOnEachWorkDate() {
        PayPolicy january = policy(START, LocalDate.of(2026, 1, 15), "100", "10");
        january.setBonusRule(Map.of("metrics", List.of("DELIVERED_ORDERS"),
                "tiers", List.of(Map.of("minimum", 1, "amount", 20), Map.of("minimum", 2, "amount", 50))));
        PayPolicy later = policy(LocalDate.of(2026, 1, 16), null, "200", "30");
        later.setBonusRule(Map.of("metrics", List.of("DELIVERED_ORDERS"),
                "tiers", List.of(Map.of("minimum", 1, "amount", 80))));

        PayrollCalculator.Result result = PayrollCalculator.calculate(new PayrollCalculator.Input(List.of(january, later), END,
                List.of(new PayrollCalculator.DeliveredOrder(1L, LocalDate.of(2026, 1, 10), false, false),
                        new PayrollCalculator.DeliveredOrder(2L, LocalDate.of(2026, 1, 20), false, false)),
                List.of(), List.of()));

        assertEquals(new BigDecimal("300"), result.orderAmount());
        assertEquals(new BigDecimal("80"), result.bonusAmount());
    }

    @Test
    void appliesRemoteAndFuelAllowanceAndPenalizesFailedOrderOnlyOnce() {
        PayPolicy policy = policy(START, null, "100", "0");
        policy.setAllowanceRule(Map.of("remotePerOrder", 12, "fuelPerTrip", 30));
        policy.setPenaltyRule(Map.of("PENALTY_FAIL", 40));

        PayrollCalculator.Result result = PayrollCalculator.calculate(new PayrollCalculator.Input(List.of(policy), END,
                List.of(new PayrollCalculator.DeliveredOrder(1L, START, true, false)),
                List.of(new PayrollCalculator.CompletedTrip(7L, START)),
                List.of(new PayrollCalculator.FaultyFailure(2L, START),
                        new PayrollCalculator.FaultyFailure(2L, START))));

        assertEquals(new BigDecimal("42"), result.allowanceAmount());
        assertEquals(new BigDecimal("40"), result.penaltyAmount());
        assertEquals(1, result.items().stream().filter(item -> item.type() == ItemType.PENALTY_FAIL).count());
    }

    @Test
    void fixedAllowanceIsOnlyPaidWhenThereIsCompletedWork() {
        PayPolicy policy = policy(START, null, "0", "0");
        policy.setAllowanceRule(Map.of("mode", "FIXED_PER_PERIOD", "amount", 75));

        PayrollCalculator.Result empty = PayrollCalculator.calculate(new PayrollCalculator.Input(List.of(policy), END, List.of(), List.of(), List.of()));
        PayrollCalculator.Result worked = PayrollCalculator.calculate(new PayrollCalculator.Input(List.of(policy), END,
                List.of(new PayrollCalculator.DeliveredOrder(1L, START, false, false)), List.of(), List.of()));

        assertEquals(BigDecimal.ZERO, empty.allowanceAmount());
        assertEquals(new BigDecimal("75"), worked.allowanceAmount());
    }

    @Test
    void reportsWorkWhoseDateHasNoApplicablePolicy() {
        PayPolicy policy = policy(LocalDate.of(2026, 1, 5), null, "10", "0");

        PayrollCalculator.Result result = PayrollCalculator.calculate(new PayrollCalculator.Input(List.of(policy), END,
                List.of(new PayrollCalculator.DeliveredOrder(17L, START, false, false)), List.of(), List.of()));

        assertEquals(1, result.missingPolicyWork().size());
        assertEquals(17L, result.missingPolicyWork().getFirst().activityId());
        assertTrue(result.items().isEmpty());
    }

    private static PayPolicy policy(LocalDate from, LocalDate to, String order, String trip) {
        PayPolicy policy = new PayPolicy();
        policy.setEffectiveFrom(from);
        policy.setEffectiveTo(to);
        policy.setPerOrderAmount(new BigDecimal(order));
        policy.setPerTripAmount(new BigDecimal(trip));
        return policy;
    }
}
