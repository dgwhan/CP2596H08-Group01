package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.BonusTierForm;
import com.example.logistics.accountant.dto.EventAdjustmentForm;
import com.example.logistics.accountant.dto.PayPolicyForm;
import com.example.logistics.accountant.dto.PayPolicyForm.AllowanceMode;
import com.example.logistics.accountant.dto.PayPolicyForm.BonusMetric;
import com.example.logistics.entities.PayPolicy;
import com.example.logistics.entities.enums.ItemType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class PayPolicyFormService {
    public PayPolicyForm newForm() {
        PayPolicyForm form = new PayPolicyForm();
        form.setEventAdjustments(new ArrayList<>(List.of(
                new EventAdjustmentForm("Violation-related adjustment", BigDecimal.ZERO))));
        padTiers(form);
        return form;
    }

    public PayPolicyForm toForm(PayPolicy policy) {
        PayPolicyForm form = newForm();
        form.setStaffType(policy.getStaffType());
        form.setEffectiveFrom(policy.getEffectiveFrom());
        form.setEffectiveTo(policy.getEffectiveTo());
        form.setPerOrderAmount(policy.getPerOrderAmount());
        form.setPerTripAmount(policy.getPerTripAmount());
        mapBonus(policy.getBonusRule(), form);
        mapAllowance(policy.getAllowanceRule(), form);
        mapAdjustments(policy.getPenaltyRule(), form);
        mapExtras(policy, form);
        padTiers(form);
        return form;
    }

    public boolean hasLegacyRules(PayPolicy policy) {
        Map<String, Object> bonus = policy.getBonusRule();
        if (bonus != null) {
            Object metrics = bonus.get("metrics");
            if (metrics instanceof List<?> values && values.stream()
                    .anyMatch(value -> BonusMetric.WORKED_SHIFTS.name().equals(String.valueOf(value)))) return true;
            if (BonusMetric.WORKED_SHIFTS.name().equals(String.valueOf(bonus.get("metric")))) return true;
        }
        Map<String, Object> allowance = policy.getAllowanceRule();
        if (allowance != null && AllowanceMode.PER_SHIFT.name().equals(String.valueOf(allowance.get("mode")))) return true;
        return false;
    }

    private static void mapBonus(Map<String, Object> bonus, PayPolicyForm form) {
        if (bonus == null) return;
        Object metrics = bonus.get("metrics");
        if (metrics instanceof List<?> values) {
            form.setBonusMetrics(values.stream().map(String::valueOf)
                    .filter(value -> !BonusMetric.WORKED_SHIFTS.name().equals(value))
                    .map(BonusMetric::valueOf).toList());
        } else if (bonus.get("metric") != null
                && !BonusMetric.WORKED_SHIFTS.name().equals(String.valueOf(bonus.get("metric")))) {
            form.setBonusMetrics(List.of(BonusMetric.valueOf(String.valueOf(bonus.get("metric")))));
        }
        if (form.getBonusMetrics().isEmpty()) return;
        form.getBonusTiers().clear();
        if (bonus.get("tiers") instanceof List<?> tiers) {
            for (Object value : tiers) {
                if (value instanceof Map<?, ?> tier) addTier(form, tier.get("minimum"), tier.get("amount"));
            }
        } else {
            addTier(form, bonus.get("minimum"), bonus.get("amount"));
        }
    }

    private static void addTier(PayPolicyForm form, Object minimum, Object amount) {
        if (minimum == null || amount == null) return;
        BonusTierForm tier = new BonusTierForm();
        tier.setThreshold(new BigDecimal(minimum.toString()).intValue());
        tier.setAmount(new BigDecimal(amount.toString()));
        form.getBonusTiers().add(tier);
    }

    private static void padTiers(PayPolicyForm form) {
        while (form.getBonusTiers().size() < 3) form.getBonusTiers().add(new BonusTierForm());
    }

    private static void mapExtras(PayPolicy policy, PayPolicyForm form) {
        form.setLatePenaltyAmount(amount(policy.getPenaltyRule(), ItemType.PENALTY_LATE.name()));
        form.setFailPenaltyAmount(amount(policy.getPenaltyRule(), ItemType.PENALTY_FAIL.name()));
        form.setRemoteOrderAmount(amount(policy.getAllowanceRule(), "remotePerOrder"));
        form.setFuelPerTripAmount(amount(policy.getAllowanceRule(), "fuelPerTrip"));
    }

    private static BigDecimal amount(Map<String, Object> rule, String key) {
        return rule == null || rule.get(key) == null ? null : new BigDecimal(rule.get(key).toString());
    }

    private static void mapAllowance(Map<String, Object> allowance, PayPolicyForm form) {
        if (allowance != null && AllowanceMode.FIXED_PER_PERIOD.name().equals(String.valueOf(allowance.get("mode")))) {
            form.setAllowanceMode(AllowanceMode.FIXED_PER_PERIOD);
            form.setAllowanceAmount(new BigDecimal(allowance.get("amount").toString()));
        }
    }

    private static void mapAdjustments(Map<String, Object> rule, PayPolicyForm form) {
        form.getEventAdjustments().clear();
        if (rule == null) return;
        Object custom = rule.get("adjustments");
        if (custom instanceof List<?> values) {
            for (Object value : values) {
                if (value instanceof Map<?, ?> item && item.get("name") != null && item.get("amount") != null) {
                    form.getEventAdjustments().add(new EventAdjustmentForm(String.valueOf(item.get("name")),
                            new BigDecimal(item.get("amount").toString())));
                }
            }
        } else {
            addLegacyAdjustment(rule, form, ItemType.PENALTY_VIOLATION, "Violation-related adjustment");
        }
    }

    private static void addLegacyAdjustment(Map<String, Object> rule, PayPolicyForm form, ItemType type, String label) {
        if (rule.containsKey(type.name())) {
            Object amount = rule.get(type.name());
            form.getEventAdjustments().add(new EventAdjustmentForm(label,
                    amount == null ? BigDecimal.ZERO : new BigDecimal(amount.toString())));
        }
    }
}