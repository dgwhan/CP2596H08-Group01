package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.PayPolicyForm;
import com.example.logistics.accountant.dto.BonusTierForm;
import com.example.logistics.accountant.dto.EventAdjustmentForm;
import com.example.logistics.accountant.dto.PayPolicyAdjustmentRow;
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
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PayPolicyService {
    private static final String OVERLAP_CONSTRAINT = "ex_pay_policy_effective_overlap";
    private static final LocalDate OPEN_ENDED_POLICY_BOUND = LocalDate.of(9999, 12, 31);

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final PayPolicyRepository policies;
    private final UserAccountRepository users;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<PayPolicyListItem> list(StaffType staffTypeFilter, PolicyEffectivity effectivityFilter) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Set<Long> usedIds = policies.findPolicyIdsInUse(PayrollStatus.CANCELLED);
        Set<Long> referencedIds = policies.findReferencedPolicyIds();
        Set<Long> activeIds = policies.findPolicyIdsInActivePeriods(PayrollStatus.CANCELLED);
        return policies.findAllByOrderByEffectiveFromDescIdDesc().stream()
                .map(policy -> toListItem(policy, today, usedIds.contains(policy.getId()),
                        referencedIds.contains(policy.getId()), activeIds.contains(policy.getId())))
                .filter(item -> staffTypeFilter == null || item.policy().getStaffType() == staffTypeFilter)
                .filter(item -> effectivityFilter == null || item.effectivity() == effectivityFilter)
                .toList();
    }

    @Transactional(readOnly = true)
    public PayPolicyListItem getDetail(Long id) {
        PayPolicy policy = getById(id);
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        boolean used = policies.isInUse(id, PayrollStatus.CANCELLED);
        boolean referenced = policies.isReferenced(id);
        boolean active = policies.findPolicyIdsInActivePeriods(PayrollStatus.CANCELLED).contains(id);
        return toListItem(policy, today, used, referenced, active);
    }

    private static PayPolicyListItem toListItem(PayPolicy policy, LocalDate today,
                                                boolean used, boolean referenced, boolean active) {
        boolean editable = !used && !active && today.isBefore(policy.getEffectiveFrom());
        return new PayPolicyListItem(policy, used, effectivity(policy, today),
                bonusSummary(policy.getBonusRule()), allowanceSummary(policy.getAllowanceRule()),
                penaltySummary(policy.getPenaltyRule()), bonusListValue(policy.getBonusRule()),
                allowanceListValue(policy.getAllowanceRule()), adjustmentCount(policy.getPenaltyRule()),
                referenced, editable, editable && !referenced,
                bonusCondition(policy.getBonusRule()), highestBonus(policy.getBonusRule()),
                allowanceType(policy.getAllowanceRule()), ruleAmount(policy.getAllowanceRule()),
                adjustmentRows(policy.getPenaltyRule()));
    }

    @Transactional
    public PayPolicy create(PayPolicyForm form, Long confirmEndPolicyId, String loginEmail) {
        validate(form);
        StaffType staffType = form.getStaffType();
        LocalDate from = form.getEffectiveFrom();
        LocalDate to = form.getEffectiveTo();

        List<PayPolicy> conflicts = policies.findOverlapping(staffType, from,
                to == null ? OPEN_ENDED_POLICY_BOUND : to, 0L);
        PayPolicy policyToEnd = null;
        if (!conflicts.isEmpty() && conflicts.size() == 1) {
            PayPolicy conflict = conflicts.getFirst();
            if (conflict.getEffectiveTo() == null && from.isAfter(conflict.getEffectiveFrom())) {
                if (confirmEndPolicyId == null || !confirmEndPolicyId.equals(conflict.getId())) {
                    throw overlapMessage(staffType, conflict);
                }
                LocalDate previousPolicyEnd = from.minusDays(1);
                LocalDate latestUsedEnd = policies.findLatestUsedPeriodEnd(conflict.getId(), PayrollStatus.CANCELLED);
                if (latestUsedEnd != null && previousPolicyEnd.isBefore(latestUsedEnd)) {
                    throw new IllegalArgumentException("The current policy is used by a calculated payroll period through "
                            + latestUsedEnd + ". The new policy cannot start before that period ends.");
                }
                policyToEnd = conflict;
            } else {
                throw overlapMessage(staffType, conflict);
            }
        } else if (!conflicts.isEmpty()) {
            throw overlapMessage(staffType, conflicts.getFirst());
        } else if (confirmEndPolicyId != null) {
            throw new IllegalArgumentException("The policy changed while you were confirming. Review the dates and try again.");
        }

        UserAccount actor = requireAccountant(loginEmail);

        if (policyToEnd != null) {
            Map<String, Object> before = auditValue(policyToEnd);
            policyToEnd.setEffectiveTo(from.minusDays(1));
            policies.saveAndFlush(policyToEnd);
            audit.record(actor, "PAY_POLICY", policyToEnd.getId(), "END", before, auditValue(policyToEnd));
        }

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

    @Transactional(readOnly = true)
    public boolean isEditable(Long id) {
        PayPolicy policy = getById(id);
        return LocalDate.now(BUSINESS_ZONE).isBefore(policy.getEffectiveFrom())
                && !policies.findPolicyIdsInActivePeriods(PayrollStatus.CANCELLED).contains(id);
    }

    @Transactional(readOnly = true)
    public List<PayPolicy> openEndedPolicies() {
        return policies.findAllByOrderByEffectiveFromDescIdDesc().stream()
                .filter(policy -> policy.getEffectiveTo() == null)
                .toList();
    }

    @Transactional
    public void deleteUnused(Long id, String loginEmail) {
        PayPolicy policy = getById(id);
        if (policies.isInUse(id, PayrollStatus.CANCELLED)) {
            throw new IllegalArgumentException("A policy used by a calculated payroll period cannot be deleted.");
        }
        if (!LocalDate.now(BUSINESS_ZONE).isBefore(policy.getEffectiveFrom())) {
            throw new IllegalArgumentException("An effective policy cannot be deleted. Create a new policy to change future terms.");
        }
        if (policies.isReferenced(id)) {
            throw new IllegalArgumentException("Remove the related draft payroll period before deleting this policy.");
        }
        UserAccount actor = requireAccountant(loginEmail);
        Map<String, Object> before = auditValue(policy);
        policies.delete(policy);
        audit.record(actor, "PAY_POLICY", id, "DELETE", before, null);
    }

    @Transactional
    public PayPolicy updateUnused(Long id, PayPolicyForm form, String loginEmail) {
        validate(form);
        PayPolicy policy = getById(id);
        if (policies.isInUse(id, PayrollStatus.CANCELLED)) {
            throw new IllegalArgumentException("This policy has been used by a payroll period. You can only set its end date.");
        }
        if (policies.findPolicyIdsInActivePeriods(PayrollStatus.CANCELLED).contains(id)) {
            throw new IllegalArgumentException("This policy is attached to a draft payroll period and cannot be edited.");
        }
        if (!LocalDate.now(BUSINESS_ZONE).isBefore(policy.getEffectiveFrom())) {
            throw new IllegalArgumentException("An effective policy cannot be edited. Create a new policy to change future terms.");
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
        if (hasBonusTargets && form.getBonusMetrics().contains(BonusMetric.WORKED_SHIFTS)) {
            throw new IllegalArgumentException("Bonuses can currently target delivered orders or completed trips only.");
        }
        List<BonusTierForm> tiers = filledTiers(form);
        if (tiers.stream().anyMatch(t -> t.getThreshold() == null || t.getAmount() == null || t.getThreshold() < 1)) {
            throw new IllegalArgumentException("Bonus tiers need both a target count of at least 1 and an amount.");
        }
        if (hasBonusTargets == tiers.isEmpty()) {
            throw new IllegalArgumentException("Bonus tiers and at least one bonus target must be filled together.");
        }
        if (tiers.stream().map(BonusTierForm::getThreshold).distinct().count() != tiers.size()) {
            throw new IllegalArgumentException("Bonus tiers must have different target counts.");
        }
        tiers.forEach(t -> validateAmount(t.getAmount(), "Bonus tiers amount"));
        validateOptionalAmount(form.getLatePenaltyAmount(), "Late-delivery penalty");
        validateOptionalAmount(form.getFailPenaltyAmount(), "Failed-delivery penalty");
        validateOptionalAmount(form.getRemoteOrderAmount(), "Remote-area allowance");
        validateOptionalAmount(form.getFuelPerTripAmount(), "Fuel allowance");

        if ((form.getAllowanceMode() == null) != (form.getAllowanceAmount() == null)) {
            throw new IllegalArgumentException("Choose an allowance type and enter its amount, or leave both empty.");
        }
        if (form.getAllowanceMode() == AllowanceMode.PER_SHIFT) {
            throw new IllegalArgumentException("Per-shift allowances are unavailable until actual shift attendance is supported.");
        }

        validateOptionalAmount(form.getAllowanceAmount(), "Allowance amount");
        List<EventAdjustmentForm> adjustments = form.getEventAdjustments() == null ? List.of() : form.getEventAdjustments();
        if (adjustments.size() > 20) throw new IllegalArgumentException("A policy can contain at most 20 event adjustments.");
        java.util.Set<String> names = new java.util.HashSet<>();
        for (EventAdjustmentForm adjustment : adjustments) {
            if (adjustment == null || adjustment.getName() == null || adjustment.getName().isBlank()) {
                throw new IllegalArgumentException("Enter a name for each event adjustment.");
            }
            if (adjustment.getName().trim().length() > 80) throw new IllegalArgumentException("Adjustment names must be 80 characters or fewer.");
            if (!names.add(adjustment.getName().trim().toLowerCase(java.util.Locale.ROOT))) {
                throw new IllegalArgumentException("Event adjustment names must be unique within a policy.");
            }
            validateAmount(adjustment.getAmount(), adjustment.getName());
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
        rule.put("tiers", filledTiers(form).stream()
                .sorted(java.util.Comparator.comparing(BonusTierForm::getThreshold))
                .map(t -> Map.<String, Object>of("minimum", t.getThreshold(), "amount", t.getAmount()))
                .toList());
        rule.put("payout", "HIGHEST");
        return rule;
    }

    private static Map<String, Object> allowanceRule(PayPolicyForm form) {
        Map<String, Object> rule = new LinkedHashMap<>();
        if (form.getAllowanceMode() != null) {
            rule.put("mode", form.getAllowanceMode().name());
            rule.put("amount", form.getAllowanceAmount());
        }
        if (form.getRemoteOrderAmount() != null) rule.put("remotePerOrder", form.getRemoteOrderAmount());
        if (form.getFuelPerTripAmount() != null) rule.put("fuelPerTrip", form.getFuelPerTripAmount());
        return rule.isEmpty() ? null : rule;
    }

    private static List<BonusTierForm> filledTiers(PayPolicyForm form) {
        return form.getBonusTiers().stream()
                .filter(t -> t != null && (t.getThreshold() != null || t.getAmount() != null))
                .toList();
    }

    private static Map<String, Object> penaltyRule(PayPolicyForm form) {
        Map<String, Object> rule = new LinkedHashMap<>();
        List<Map<String, Object>> adjustments = (form.getEventAdjustments() == null ? List.<EventAdjustmentForm>of() : form.getEventAdjustments())
                .stream().filter(adjustment -> adjustment != null)
                .map(adjustment -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", adjustment.getName().trim());
                    item.put("amount", adjustment.getAmount());
                    return item;
                }).toList();
        rule.put("adjustments", adjustments);
        if (form.getLatePenaltyAmount() != null) rule.put(ItemType.PENALTY_LATE.name(), form.getLatePenaltyAmount());
        if (form.getFailPenaltyAmount() != null) rule.put(ItemType.PENALTY_FAIL.name(), form.getFailPenaltyAmount());
        return rule;
    }

    private static String bonusSummary(Map<String, Object> rule) {
        if (rule == null) return "—";
        String text = bonusCondition(rule);
        return text.isEmpty() ? "—" : text.replace("\n", "; ");
    }

    private static String allowanceSummary(Map<String, Object> rule) {
        String text = allowanceType(rule);
        if (rule != null && rule.get("amount") != null) text += " · Fixed amount " + money(rule.get("amount"));
        return text.isEmpty() ? "—" : text;
    }

    private static String money(Object value) {
        return MoneyDisplay.vnd(new BigDecimal(value.toString()));
    }

    // Handles both tiered rules and the older single minimum/amount rules.
    private static List<Map<?, ?>> tiers(Map<String, Object> rule) {
        if (rule == null) return List.of();
        List<Map<?, ?>> result = new java.util.ArrayList<>();
        if (rule.get("tiers") instanceof List<?> values) {
            for (Object value : values) if (value instanceof Map<?, ?> tier) result.add(tier);
        } else if (rule.get("minimum") != null && rule.get("amount") != null) {
            result.add(rule);
        }
        return result;
    }

    private static String penaltySummary(Map<String, Object> rule) {
        if (rule == null) return "—";
        List<String> items = new java.util.ArrayList<>();
        Object custom = rule.get("adjustments");
        if (custom instanceof List<?> values) {
            for (Object value : values) {
                if (value instanceof Map<?, ?> item && item.get("name") != null && item.get("amount") != null) {
                    items.add(item.get("name") + ": " + MoneyDisplay.vnd(new BigDecimal(item.get("amount").toString())));
                }
            }
        }
        for (ItemType type : List.of(ItemType.PENALTY_FAIL, ItemType.PENALTY_LATE, ItemType.PENALTY_VIOLATION)) {
            Object amount = rule.get(type.name());
            if (amount != null) {
                String label = switch (type) {
                    case PENALTY_FAIL -> "Failed delivery adjustment";
                    case PENALTY_LATE -> "Late delivery adjustment";
                    case PENALTY_VIOLATION -> "Violation-related adjustment";
                    default -> type.name();
                };
                items.add(label + ": " + MoneyDisplay.vnd(new BigDecimal(amount.toString())));
            }
        }
        return items.isEmpty() ? "—" : String.join("; ", items);
    }

    private static String bonusListValue(Map<String, Object> rule) {
        return bonusSummary(rule);
    }

    private static String bonusCondition(Map<String, Object> rule) {
        if (rule == null) return "";
        Object rawMetrics = rule.get("metrics");
        List<String> metrics = rawMetrics instanceof List<?> values
                ? values.stream().map(String::valueOf).toList()
                : rule.get("metric") == null ? List.of() : List.of(String.valueOf(rule.get("metric")));
        List<Map<?, ?>> tierList = tiers(rule);
        if (metrics.isEmpty() || tierList.isEmpty()) return "";

        if (tierList.size() == 1) {
            Map<?, ?> t = tierList.getFirst();
            String targets = metrics.stream()
                    .map(PayPolicyService::bonusTargetLabel)
                    .collect(java.util.stream.Collectors.joining(" or "));
            return "≥ " + t.get("minimum") + " " + targets + ": " + money(t.get("amount"));
        }

        String shortTarget = bonusShortTarget(metrics);
        List<String> lines = new java.util.ArrayList<>(tierList.size());
        for (int i = 0; i < tierList.size(); i++) {
            Map<?, ?> t = tierList.get(i);
            lines.add("Tier " + (i + 1) + ": From " + t.get("minimum") + " " + shortTarget + " → " + money(t.get("amount")));
        }
        return String.join("\n", lines);
    }

    private static String bonusTargetLabel(String metric) {
        return switch (BonusMetric.valueOf(metric)) {
            case DELIVERED_ORDERS -> "delivered orders";
            case COMPLETED_TRIPS -> "completed trips";
            case WORKED_SHIFTS -> "worked shifts";
        };
    }

    private static String bonusShortTarget(List<String> metrics) {
        boolean hasOrders = metrics.contains(BonusMetric.DELIVERED_ORDERS.name());
        boolean hasTrips = metrics.contains(BonusMetric.COMPLETED_TRIPS.name());
        if (hasOrders && hasTrips) return "orders/trips";
        if (hasOrders) return "delivered orders";
        if (hasTrips) return "completed trips";
        return "worked shifts";
    }

    private static BigDecimal highestBonus(Map<String, Object> rule) {
        return tiers(rule).isEmpty() ? null
                : new BigDecimal(tiers(rule).getLast().get("amount").toString());
    }

    private static BigDecimal ruleAmount(Map<String, Object> rule) {
        if (rule == null || rule.get("amount") == null) return null;
        return new BigDecimal(rule.get("amount").toString());
    }

    private static String allowanceType(Map<String, Object> rule) {
        if (rule == null) return "";
        List<String> parts = new java.util.ArrayList<>();
        if (rule.get("mode") != null) {
            String mode = String.valueOf(rule.get("mode"));
            parts.add("PER_SHIFT".equals(mode) ? AllowanceMode.PER_SHIFT.getLabel()
                    : AllowanceMode.FIXED_PER_PERIOD.getLabel());
        }
        if (rule.get("remotePerOrder") != null) parts.add("Remote area " + money(rule.get("remotePerOrder")) + " per order");
        if (rule.get("fuelPerTrip") != null) parts.add("Fuel " + money(rule.get("fuelPerTrip")) + " per trip");
        return String.join(" · ", parts);
    }

    private static List<PayPolicyAdjustmentRow> adjustmentRows(Map<String, Object> rule) {
        if (rule == null) return List.of();
        List<PayPolicyAdjustmentRow> rows = new java.util.ArrayList<>();
        Object rawAdjustments = rule.get("adjustments");
        if (rawAdjustments instanceof List<?> values) {
            for (Object value : values) {
                if (value instanceof Map<?, ?> item && item.get("name") != null && item.get("amount") != null) {
                    rows.add(new PayPolicyAdjustmentRow(String.valueOf(item.get("name")),
                            item.get("type") == null ? null : String.valueOf(item.get("type")),
                            new BigDecimal(item.get("amount").toString())));
                }
            }
        }
        for (ItemType type : List.of(ItemType.PENALTY_FAIL, ItemType.PENALTY_LATE, ItemType.PENALTY_VIOLATION)) {
            Object amount = rule.get(type.name());
            if (amount != null) {
                String label = switch (type) {
                    case PENALTY_FAIL -> "Failed delivery adjustment";
                    case PENALTY_LATE -> "Late delivery adjustment";
                    case PENALTY_VIOLATION -> "Violation-related adjustment";
                    default -> type.name();
                };
                rows.add(new PayPolicyAdjustmentRow(label, "Deduction", new BigDecimal(amount.toString())));
            }
        }
        return List.copyOf(rows);
    }

    private static String allowanceListValue(Map<String, Object> rule) {
        return allowanceSummary(rule);
    }

    private static String adjustmentCount(Map<String, Object> rule) {
        if (rule == null) return "—";
        Object rawAdjustments = rule.get("adjustments");
        long count = rawAdjustments instanceof List<?> adjustments
                ? adjustments.stream().filter(Map.class::isInstance).count() : 0;
        count += List.of(ItemType.PENALTY_FAIL, ItemType.PENALTY_LATE, ItemType.PENALTY_VIOLATION).stream()
                .filter(type -> rule.get(type.name()) != null)
                .count();
        return count == 0 ? "—" : count + (count == 1 ? " rule" : " rules");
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
