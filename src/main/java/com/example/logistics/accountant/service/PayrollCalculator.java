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
    public record Result(List<Item> items, BigDecimal orderAmount, BigDecimal tripAmount, BigDecimal bonusAmount,
                         BigDecimal allowanceAmount, BigDecimal penaltyAmount, BigDecimal netPay) {}

    public static Result calculate(List<PayPolicy> policies, LocalDate periodEnd, List<DeliveredOrder> orders,
                                   List<CompletedTrip> trips, List<FaultyFailure> failures) {
        List<Item> items = new ArrayList<>();

        orders.stream().collect(java.util.stream.Collectors.toMap(DeliveredOrder::orderId, o -> o, (a, b) -> a,
                java.util.LinkedHashMap::new)).values().forEach(o -> {
            PayPolicy p = policyOn(policies, o.date());
            items.add(new Item(ItemType.ORDER, o.orderId(), null, p, p.getPerOrderAmount()));
            if (o.remote()) add(items, ItemType.ALLOWANCE, o.orderId(), null, p,
                    money(p.getAllowanceRule(), "remotePerOrder"));
            if (o.late()) add(items, ItemType.PENALTY_LATE, o.orderId(), null, p,
                    money(p.getPenaltyRule(), ItemType.PENALTY_LATE.name()));
        });

        trips.stream().distinct().forEach(t -> {
            PayPolicy p = policyOn(policies, t.date());
            items.add(new Item(ItemType.TRIP, null, t.tripId(), p, p.getPerTripAmount()));
            add(items, ItemType.ALLOWANCE, null, t.tripId(), p, money(p.getAllowanceRule(), "fuelPerTrip"));
        });

        // Once per order, even when the same order failed several times.
        failures.stream().collect(java.util.stream.Collectors.toMap(FaultyFailure::orderId, f -> f, (a, b) -> a,
                java.util.LinkedHashMap::new)).values().forEach(f -> {
            PayPolicy p = policyOn(policies, f.date());
            add(items, ItemType.PENALTY_FAIL, f.orderId(), null, p,
                    money(p.getPenaltyRule(), ItemType.PENALTY_FAIL.name()));
        });

        // Monthly items follow the policy in force on the last day of the period.
        PayPolicy last = policyOn(policies, periodEnd);
        Map<String, Object> allowance = last.getAllowanceRule();
        if (allowance != null && "FIXED_PER_PERIOD".equals(allowance.get("mode"))) {
            add(items, ItemType.ALLOWANCE, null, null, last, money(allowance, "amount"));
        }
        add(items, ItemType.BONUS, null, null, last, bonus(last.getBonusRule(),
                items.stream().filter(i -> i.type() == ItemType.ORDER).count(),
                items.stream().filter(i -> i.type() == ItemType.TRIP).count()));

        BigDecimal orderPay = sum(items, ItemType.ORDER);
        BigDecimal tripPay = sum(items, ItemType.TRIP);
        BigDecimal bonusPay = sum(items, ItemType.BONUS);
        BigDecimal allowancePay = sum(items, ItemType.ALLOWANCE);
        BigDecimal penalty = sum(items, ItemType.PENALTY_LATE).add(sum(items, ItemType.PENALTY_FAIL));
        BigDecimal net = orderPay.add(tripPay).add(bonusPay).add(allowancePay).subtract(penalty);
        return new Result(List.copyOf(items), orderPay, tripPay, bonusPay, allowancePay, penalty, net);
    }

    private static PayPolicy policyOn(List<PayPolicy> policies, LocalDate date) {
        return policies.stream()
                .filter(p -> !date.isBefore(p.getEffectiveFrom())
                        && (p.getEffectiveTo() == null || !date.isAfter(p.getEffectiveTo())))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No pay policy covers " + date + "."));
    }

    // Highest tier reached by any selected target.
    private static BigDecimal bonus(Map<String, Object> rule, long orderCount, long tripCount) {
        if (rule == null || !(rule.get("metrics") instanceof List<?> metrics)) return BigDecimal.ZERO;
        long count = 0;
        if (metrics.contains("DELIVERED_ORDERS")) count = orderCount;
        if (metrics.contains("COMPLETED_TRIPS")) count = Math.max(count, tripCount);
        List<?> tiers = rule.get("tiers") instanceof List<?> values ? values : List.of(rule);
        long reached = 0;
        BigDecimal amount = BigDecimal.ZERO;
        for (Object value : tiers) {
            if (!(value instanceof Map<?, ?> tier) || tier.get("minimum") == null || tier.get("amount") == null) continue;
            long minimum = new BigDecimal(tier.get("minimum").toString()).longValue();
            if (count >= minimum && minimum > reached) {
                reached = minimum;
                amount = new BigDecimal(tier.get("amount").toString());
            }
        }
        return amount;
    }

    private static BigDecimal money(Map<String, Object> rule, String key) {
        return rule == null || rule.get(key) == null ? BigDecimal.ZERO : new BigDecimal(rule.get(key).toString());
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