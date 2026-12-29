package com.example.logistics.accountant.service;

import com.example.logistics.entities.PayPolicy;
import com.example.logistics.entities.enums.ItemType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Pay formulas for one staff member in one period. No database access. */
public final class PayrollCalculator {
    private PayrollCalculator() {}

    public record DeliveredOrder(Long orderId, LocalDate date, boolean remote, boolean late) {}
    public record CompletedTrip(Long tripId, LocalDate date) {}
    /** A failed delivery that is the staff member's fault. */
    public record FaultyFailure(Long orderId, LocalDate date) {}
    public record Item(ItemType type, Long orderId, Long tripId, PayPolicy policy, BigDecimal amount) {}
    public record Input(List<PayPolicy> policies, LocalDate periodEnd, List<DeliveredOrder> orders,
                        List<CompletedTrip> trips, List<FaultyFailure> failures) {}
    public record UnpricedWork(String activityType, Long activityId, LocalDate workDate) {}
    public record Result(List<Item> items, List<UnpricedWork> missingPolicyWork, BigDecimal orderAmount,
                         BigDecimal tripAmount, BigDecimal bonusAmount, BigDecimal allowanceAmount,
                         BigDecimal penaltyAmount, BigDecimal netPay) {}

    public static Result calculate(Input input) {
        List<PayPolicy> policies = input.policies();
        LocalDate periodEnd = input.periodEnd();
        List<DeliveredOrder> orders = input.orders();
        List<CompletedTrip> trips = input.trips();
        List<FaultyFailure> failures = input.failures();
        List<Item> items = new ArrayList<>();
        List<UnpricedWork> missing = new ArrayList<>();

        orders.stream().collect(java.util.stream.Collectors.toMap(DeliveredOrder::orderId, o -> o, (a, b) -> a,
                java.util.LinkedHashMap::new)).values().forEach(o -> {
            PayPolicy p = policyOn(policies, o.date());
            if (p == null) { missing.add(new UnpricedWork("ORDER", o.orderId(), o.date())); return; }
            items.add(new Item(ItemType.ORDER, o.orderId(), null, p, p.getPerOrderAmount()));
            PayPolicyRules.AllowanceRule allowance = PayPolicyRules.allowance(p.getAllowanceRule());
            PayPolicyRules.PenaltyRule penalty = PayPolicyRules.penalty(p.getPenaltyRule());
            if (o.remote()) add(items, ItemType.ALLOWANCE, o.orderId(), null, p, allowance.remotePerOrder());
            if (o.late()) add(items, ItemType.PENALTY_LATE, o.orderId(), null, p, penalty.late());
        });

        trips.stream().distinct().forEach(t -> {
            PayPolicy p = policyOn(policies, t.date());
            if (p == null) { missing.add(new UnpricedWork("TRIP", t.tripId(), t.date())); return; }
            items.add(new Item(ItemType.TRIP, null, t.tripId(), p, p.getPerTripAmount()));
            add(items, ItemType.ALLOWANCE, null, t.tripId(), p,
                    PayPolicyRules.allowance(p.getAllowanceRule()).fuelPerTrip());
        });

        // Once per order, even when the same order failed several times.
        failures.stream().collect(java.util.stream.Collectors.toMap(FaultyFailure::orderId, f -> f, (a, b) -> a,
                java.util.LinkedHashMap::new)).values().forEach(f -> {
            PayPolicy p = policyOn(policies, f.date());
            if (p == null) { missing.add(new UnpricedWork("FAILED_ORDER", f.orderId(), f.date())); return; }
            add(items, ItemType.PENALTY_FAIL, f.orderId(), null, p,
                    PayPolicyRules.penalty(p.getPenaltyRule()).failed());
        });

        // Monthly items follow the policy in force on the last day of the period.
        PayPolicy last = policyOn(policies, periodEnd);
        if (last != null) {
            PayPolicyRules.AllowanceRule allowance = PayPolicyRules.allowance(last.getAllowanceRule());
            if (allowance.mode() != null && "FIXED_PER_PERIOD".equals(allowance.mode())
                    && (!orders.isEmpty() || !trips.isEmpty())) {
                add(items, ItemType.ALLOWANCE, null, null, last, allowance.amount());
            }
            add(items, ItemType.BONUS, null, null, last, bonus(PayPolicyRules.bonus(last.getBonusRule()),
                    items.stream().filter(i -> i.type() == ItemType.ORDER).count(),
                    items.stream().filter(i -> i.type() == ItemType.TRIP).count()));
        } else if (!orders.isEmpty() || !trips.isEmpty()) {
            missing.add(new UnpricedWork("PERIOD_END_RULES", null, periodEnd));
        }

        BigDecimal orderPay = sum(items, ItemType.ORDER);
        BigDecimal tripPay = sum(items, ItemType.TRIP);
        BigDecimal bonusPay = sum(items, ItemType.BONUS);
        BigDecimal allowancePay = sum(items, ItemType.ALLOWANCE);
        BigDecimal penalty = sum(items, ItemType.PENALTY_LATE).add(sum(items, ItemType.PENALTY_FAIL));
        BigDecimal net = orderPay.add(tripPay).add(bonusPay).add(allowancePay).subtract(penalty);
        return new Result(List.copyOf(items), List.copyOf(missing), orderPay, tripPay, bonusPay, allowancePay, penalty, net);
    }

    private static PayPolicy policyOn(List<PayPolicy> policies, LocalDate date) {
        return policies.stream()
                .filter(p -> !date.isBefore(p.getEffectiveFrom())
                        && (p.getEffectiveTo() == null || !date.isAfter(p.getEffectiveTo())))
                .findFirst()
                .orElse(null);
    }

    // Highest tier reached by any selected target.
    private static BigDecimal bonus(PayPolicyRules.BonusRule rule, long orderCount, long tripCount) {
        long count = 0;
        if (rule.metrics().contains("DELIVERED_ORDERS")) count = orderCount;
        if (rule.metrics().contains("COMPLETED_TRIPS")) count = Math.max(count, tripCount);
        long reached = 0;
        BigDecimal amount = BigDecimal.ZERO;
        for (PayPolicyRules.BonusTier tier : rule.tiers()) {
            if (count >= tier.minimum() && tier.minimum() > reached) {
                reached = tier.minimum();
                amount = tier.amount();
            }
        }
        return amount;
    }

    private static void add(List<Item> items, ItemType type, Long orderId, Long tripId, PayPolicy policy,
                            BigDecimal amount) {
        if (amount.signum() > 0) items.add(new Item(type, orderId, tripId, policy, amount));
    }

    private static BigDecimal sum(List<Item> items, ItemType type) {
        return items.stream().filter(i -> i.type() == type).map(Item::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
