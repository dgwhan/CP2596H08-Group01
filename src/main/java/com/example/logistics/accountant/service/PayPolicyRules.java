package com.example.logistics.accountant.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Typed view of legacy JSONB policy rules. Unknown legacy keys are intentionally ignored. */
public final class PayPolicyRules {
    private PayPolicyRules() {}

    public record BonusTier(long minimum, BigDecimal amount) {}
    public record BonusRule(List<String> metrics, List<BonusTier> tiers) {}
    public record AllowanceRule(String mode, BigDecimal amount, BigDecimal remotePerOrder, BigDecimal fuelPerTrip) {}
    public record PenaltyRule(BigDecimal late, BigDecimal failed) {}

    public static BonusRule bonus(Map<String, Object> json) {
        if (json == null) return new BonusRule(List.of(), List.of());
        List<String> metrics = json.get("metrics") instanceof List<?> values
                ? values.stream().map(String::valueOf).toList()
                : json.get("metric") == null ? List.of() : List.of(String.valueOf(json.get("metric")));
        List<?> rawTiers = json.get("tiers") instanceof List<?> values ? values : List.of(json);
        List<BonusTier> tiers = rawTiers.stream().filter(Map.class::isInstance).map(Map.class::cast)
                .filter(tier -> tier.get("minimum") != null && tier.get("amount") != null)
                .map(tier -> new BonusTier(new BigDecimal(tier.get("minimum").toString()).longValue(),
                        decimal(tier.get("amount"))))
                .toList();
        return new BonusRule(metrics, tiers);
    }

    public static AllowanceRule allowance(Map<String, Object> json) {
        if (json == null) return new AllowanceRule(null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        return new AllowanceRule(string(json.get("mode")), decimal(json.get("amount")),
                decimal(json.get("remotePerOrder")), decimal(json.get("fuelPerTrip")));
    }

    public static PenaltyRule penalty(Map<String, Object> json) {
        if (json == null) return new PenaltyRule(BigDecimal.ZERO, BigDecimal.ZERO);
        return new PenaltyRule(decimal(json.get("PENALTY_LATE")), decimal(json.get("PENALTY_FAIL")));
    }

    private static String string(Object value) { return value == null ? null : value.toString(); }

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }
}
