package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.PayPolicyForm;
import com.example.logistics.accountant.dto.PayPolicyListItem;
import com.example.logistics.accountant.dto.PolicyEffectivity;
import com.example.logistics.accountant.dto.PayPolicyForm.AllowanceMode;
import com.example.logistics.accountant.dto.PayPolicyForm.BonusMetric;
import com.example.logistics.accountant.repository.PayPolicyRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.ui.MoneyDisplay;
import com.example.logistics.entities.PayPolicy;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.ItemType;
import com.example.logistics.entities.enums.PayrollStatus;
import com.example.logistics.entities.enums.StaffType;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PayPolicyService {
    private static final String OVERLAP_CONSTRAINT = "ex_pay_policy_effective_overlap";
    private static final LocalDate OPEN_ENDED_POLICY_BOUND = LocalDate.of(9999, 12, 31);

    private final PayPolicyRepository policies;
    private final UserAccountRepository users;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<PayPolicyListItem> list(StaffType staffTypeFilter, PolicyEffectivity effectivityFilter) {
        LocalDate today = LocalDate.now();
        Set<Long> usedIds = policies.findPolicyIdsInUse(PayrollStatus.CANCELLED);
        return policies.findAllByOrderByEffectiveFromDescIdDesc().stream()
                .map(policy -> new PayPolicyListItem(policy, usedIds.contains(policy.getId()), effectivity(policy, today),
                        bonusSummary(policy.getBonusRule()), allowanceSummary(policy.getAllowanceRule()),
                        penaltySummary(policy.getPenaltyRule())))
                .filter(item -> staffTypeFilter == null || item.policy().getStaffType() == staffTypeFilter)
                .filter(item -> effectivityFilter == null || item.effectivity() == effectivityFilter)
                .toList();
    }

    @Transactional
    public PayPolicy create(PayPolicyForm form, String loginEmail) {
        validate(form);
        StaffType staffType = form.getStaffType();
        LocalDate from = form.getEffectiveFrom();
        LocalDate to = form.getEffectiveTo();

        List<PayPolicy> conflicts = policies.findOverlapping(staffType, from,
                to == null ? OPEN_ENDED_POLICY_BOUND : to, 0L);
        if (!conflicts.isEmpty()) {
            throw overlapMessage(staffType, conflicts.getFirst());
        }

        UserAccount actor = requireAccountant(loginEmail);

        PayPolicy policy = new PayPolicy();
        policy.setStaffType(staffType);
        policy.setEffectiveFrom(from);
        policy.setEffectiveTo(to);
        policy.setPerOrderAmount(form.getPerOrderAmount());
        policy.setPerTripAmount(form.getPerTripAmount());
        policy.setBonusRule(bonusRule(form));
        policy.setAllowanceRule(allowanceRule(form));
        policy.setPenaltyRule(penaltyRule(form));

        try {
            policies.saveAndFlush(policy);
        } catch (DataIntegrityViolationException ex) {
            if (hasConstraint(ex, OVERLAP_CONSTRAINT)) {
                throw new IllegalArgumentException(
                        "Another " + staffType + " policy overlaps these effective dates. Refresh the list and try again.");
            }
            throw ex;
        }

        audit.record(actor, "PAY_POLICY", policy.getId(), "CREATE", null, auditValue(policy));
        return policy;
    }

    @Transactional(readOnly = true)
    public PayPolicy getById(Long id) {
        return policies.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Pay policy not found."));
    }

    @Transactional(readOnly = true)
    public boolean isInUse(Long id) {
        return policies.isInUse(id, PayrollStatus.CANCELLED);
    }

    @Transactional
    public PayPolicy updateUnused(Long id, PayPolicyForm form, String loginEmail) {
        validate(form);
        PayPolicy policy = getById(id);
        if (policies.isInUse(id, PayrollStatus.CANCELLED)) {
            throw new IllegalArgumentException("This policy has been used by a payroll period. You can only set its end date.");
        }

        List<PayPolicy> conflicts = policies.findOverlapping(
                form.getStaffType(), form.getEffectiveFrom(),
                form.getEffectiveTo() == null ? OPEN_ENDED_POLICY_BOUND : form.getEffectiveTo(), id);
        if (!conflicts.isEmpty()) throw overlapMessage(form.getStaffType(), conflicts.getFirst());

        UserAccount actor = requireAccountant(loginEmail);
        Map<String, Object> before = auditValue(policy);
        applyForm(policy, form);
        try {
            policies.saveAndFlush(policy);
        } catch (DataIntegrityViolationException ex) {
            if (hasConstraint(ex, OVERLAP_CONSTRAINT)) {
                throw new IllegalArgumentException(
                        "Another " + policy.getStaffType() + " policy overlaps these effective dates. Refresh the list and try again.");
            }
            throw ex;
        }
        audit.record(actor, "PAY_POLICY", id, "UPDATE", before, auditValue(policy));
        return policy;
    }

    @Transactional
    public void endUsedPolicy(Long id, LocalDate effectiveTo, String loginEmail) {
        if (effectiveTo == null) throw new IllegalArgumentException("Effective to date is required.");
        PayPolicy policy = getById(id);
        if (!policies.isInUse(id, PayrollStatus.CANCELLED)) {
            throw new IllegalArgumentException("This policy has not been used. Edit it directly instead.");
        }
        if (policy.getEffectiveTo() != null) {
            throw new IllegalArgumentException("This policy already has an end date and cannot be changed.");
        }
        if (effectiveTo.isBefore(policy.getEffectiveFrom())) {
            throw new IllegalArgumentException("End date must be on or after the policy start date.");
        }
        LocalDate latestUsedEnd = policies.findLatestUsedPeriodEnd(id, PayrollStatus.CANCELLED);
        if (latestUsedEnd != null && effectiveTo.isBefore(latestUsedEnd)) {
            throw new IllegalArgumentException("End date cannot be earlier than the end of a payroll period that used this policy ("
                    + latestUsedEnd + ").");
        }

        UserAccount actor = requireAccountant(loginEmail);
        Map<String, Object> before = auditValue(policy);
        policy.setEffectiveTo(effectiveTo);
        try {
            policies.saveAndFlush(policy);
        } catch (DataIntegrityViolationException ex) {
            if (hasConstraint(ex, OVERLAP_CONSTRAINT)) {
                throw new IllegalArgumentException("The end date conflicts with another policy for this staff type.");
            }
            throw ex;
        }
        audit.record(actor, "PAY_POLICY", id, "END", before, auditValue(policy));
    }

    private UserAccount requireAccountant(String loginEmail) {
        UserAccount actor = users.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new IllegalStateException("Could not identify the signed-in user."));
        if (!"ACCOUNTANT".equals(actor.getRole().getCode())) {
            throw new IllegalStateException("Only an Accountant can manage pay policies.");
        }
        return actor;
    }

    private static PolicyEffectivity effectivity(PayPolicy policy, LocalDate today) {
        if (today.isBefore(policy.getEffectiveFrom())) return PolicyEffectivity.UPCOMING;
        if (policy.getEffectiveTo() != null && today.isAfter(policy.getEffectiveTo())) return PolicyEffectivity.EXPIRED;
        return PolicyEffectivity.CURRENT;
    }

    private static void validate(PayPolicyForm form) {
        if (form.getStaffType() == null) throw new IllegalArgumentException("Staff type is required.");
        if (form.getEffectiveFrom() == null) throw new IllegalArgumentException("Effective from date is required.");
        if (form.getEffectiveTo() != null && form.getEffectiveTo().isBefore(form.getEffectiveFrom())) {
            throw new IllegalArgumentException("Effective to date must be on or after effective from date.");
        }
        validateAmount(form.getPerOrderAmount(), "Per-order amount");
        validateAmount(form.getPerTripAmount(), "Per-trip amount");

        boolean hasBonusTargets = form.getBonusMetrics() != null && !form.getBonusMetrics().isEmpty();
        boolean bonusStarted = hasBonusTargets || form.getBonusThreshold() != null
                || form.getBonusAmount() != null;
        if (bonusStarted && (!hasBonusTargets || form.getBonusThreshold() == null
                || form.getBonusAmount() == null)) {
            throw new IllegalArgumentException("Choose at least one bonus target and complete its threshold and amount.");
        }

        if ((form.getAllowanceMode() == null) != (form.getAllowanceAmount() == null)) {
            throw new IllegalArgumentException("Choose an allowance type and enter its amount, or leave both empty.");
        }

        validateOptionalAmount(form.getBonusAmount(), "Bonus amount");
        validateOptionalAmount(form.getAllowanceAmount(), "Allowance amount");
        validateOptionalAmount(form.getPenaltyFailAmount(), "Failed delivery penalty");
        validateOptionalAmount(form.getPenaltyLateAmount(), "Late delivery penalty");
        validateOptionalAmount(form.getPenaltyViolationAmount(), "Violation penalty");
        if (form.isPenaltyFailEnabled() && form.getPenaltyFailAmount() == null
                || form.isPenaltyLateEnabled() && form.getPenaltyLateAmount() == null
                || form.isPenaltyViolationEnabled() && form.getPenaltyViolationAmount() == null) {
            throw new IllegalArgumentException("Enter an amount for each enabled penalty.");
        }
    }

    private static void validateAmount(BigDecimal amount, String label) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException(label + " must be zero or greater.");
        }
        if (amount.scale() > 2 || amount.precision() - amount.scale() > 16) {
            throw new IllegalArgumentException(label + " supports up to 16 integer digits and 2 decimals.");
        }
    }

    private static void validateOptionalAmount(BigDecimal amount, String label) {
        if (amount != null) validateAmount(amount, label);
    }

    private static Map<String, Object> bonusRule(PayPolicyForm form) {
        if (form.getBonusMetrics() == null || form.getBonusMetrics().isEmpty()) return null;
        Map<String, Object> rule = new LinkedHashMap<>();
        List<String> metrics = form.getBonusMetrics().stream().distinct().map(BonusMetric::name).toList();
        rule.put("metrics", metrics);
        rule.put("match", "ANY");
        rule.put("minimum", form.getBonusThreshold());
        rule.put("amount", form.getBonusAmount());
        rule.put("payout", "ONCE");
        return rule;
    }

    private static Map<String, Object> allowanceRule(PayPolicyForm form) {
        if (form.getAllowanceMode() == null) return null;
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("mode", form.getAllowanceMode().name());
        rule.put("amount", form.getAllowanceAmount());
        return rule;
    }

    private static Map<String, Object> penaltyRule(PayPolicyForm form) {
        Map<String, Object> rule = new LinkedHashMap<>();
        if (form.isPenaltyFailEnabled()) rule.put(ItemType.PENALTY_FAIL.name(), form.getPenaltyFailAmount());
        if (form.isPenaltyLateEnabled()) rule.put(ItemType.PENALTY_LATE.name(), form.getPenaltyLateAmount());
        if (form.isPenaltyViolationEnabled()) rule.put(ItemType.PENALTY_VIOLATION.name(), form.getPenaltyViolationAmount());
        return rule.isEmpty() ? null : rule;
    }

    private static String bonusSummary(Map<String, Object> rule) {
        if (rule == null) return "—";
        Object rawMetrics = rule.get("metrics");
        List<String> metrics = rawMetrics instanceof List<?> values
                ? values.stream().map(String::valueOf).toList()
                : List.of(String.valueOf(rule.get("metric")));
        String targets = metrics.stream()
                .map(value -> BonusMetric.valueOf(value).getLabel())
                .collect(java.util.stream.Collectors.joining(" or "));
        return rule.get("minimum") + "+ " + targets.toLowerCase() + " · one-time bonus "
                + MoneyDisplay.vnd(new BigDecimal(rule.get("amount").toString()));
    }

    private static String allowanceSummary(Map<String, Object> rule) {
        if (rule == null) return "—";
        AllowanceMode mode = AllowanceMode.valueOf(String.valueOf(rule.get("mode")));
        return mode.getLabel() + " · " + MoneyDisplay.vnd(new BigDecimal(rule.get("amount").toString()));
    }

    private static String penaltySummary(Map<String, Object> rule) {
        if (rule == null) return "—";
        List<String> items = new java.util.ArrayList<>();
        for (ItemType type : List.of(ItemType.PENALTY_FAIL, ItemType.PENALTY_LATE, ItemType.PENALTY_VIOLATION)) {
            Object amount = rule.get(type.name());
            if (amount != null) items.add(type.getLabel() + ": " + MoneyDisplay.vnd(new BigDecimal(amount.toString())));
        }
        return items.isEmpty() ? "—" : String.join("; ", items);
    }

    private static void applyForm(PayPolicy policy, PayPolicyForm form) {
        policy.setStaffType(form.getStaffType());
        policy.setEffectiveFrom(form.getEffectiveFrom());
        policy.setEffectiveTo(form.getEffectiveTo());
        policy.setPerOrderAmount(form.getPerOrderAmount());
        policy.setPerTripAmount(form.getPerTripAmount());
        policy.setBonusRule(bonusRule(form));
        policy.setAllowanceRule(allowanceRule(form));
        policy.setPenaltyRule(penaltyRule(form));
    }

    private static IllegalArgumentException overlapMessage(StaffType staffType, PayPolicy conflict) {
        String end = conflict.getEffectiveTo() == null ? "open-ended" : conflict.getEffectiveTo().toString();
        return new IllegalArgumentException("An " + staffType + " policy already covers "
                + conflict.getEffectiveFrom() + " through " + end + ". Choose dates outside that range.");
    }

    private static boolean hasConstraint(Throwable error, String constraint) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null && cause.getMessage().contains(constraint)) return true;
        }
        return false;
    }

    private static Map<String, Object> auditValue(PayPolicy policy) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("staffType", policy.getStaffType());
        value.put("effectiveFrom", policy.getEffectiveFrom());
        value.put("effectiveTo", policy.getEffectiveTo());
        value.put("perOrderAmount", policy.getPerOrderAmount());
        value.put("perTripAmount", policy.getPerTripAmount());
        value.put("bonusRule", policy.getBonusRule());
        value.put("allowanceRule", policy.getAllowanceRule());
        value.put("penaltyRule", policy.getPenaltyRule());
        return value;
    }
}
