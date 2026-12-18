package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.PayPolicyForm;
import com.example.logistics.accountant.dto.PayPolicyForm.AllowanceMode;
import com.example.logistics.accountant.dto.PayPolicyForm.BonusMetric;
import com.example.logistics.accountant.dto.PayPolicyListItem;
import com.example.logistics.accountant.dto.PolicyEffectivity;
import com.example.logistics.accountant.service.PayPolicyService;
import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.entities.PayPolicy;
import com.example.logistics.entities.enums.ItemType;
import com.example.logistics.entities.enums.StaffType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.util.Map;
import java.util.List;

@Controller
@RequestMapping("/payroll/policies")
@RequiredArgsConstructor
public class PayPolicyController {
    private final PayPolicyService service;

    @GetMapping
    public String list(@RequestParam(required = false) StaffType staffType,
                       @RequestParam(required = false) PolicyEffectivity effectivity,
                       @RequestParam(required = false) Long edit,
                       @RequestParam(required = false) Long end,
                       Model model) {
        if (!model.containsAttribute("policyForm")) model.addAttribute("policyForm", new PayPolicyForm());
        addPageData(model, staffType, effectivity);

        try {
            if (edit != null) {
                PayPolicy policy = service.getById(edit);
                if (service.isInUse(edit)) {
                    model.addAttribute("error", "This policy has been used. Use End policy to set its end date only.");
                } else {
                    model.addAttribute("editingId", edit);
                    model.addAttribute("policyForm", toForm(policy));
                }
            } else if (end != null) {
                PayPolicy policy = service.getById(end);
                if (!service.isInUse(end)) {
                    model.addAttribute("error", "This policy has not been used. You can edit it instead.");
                } else {
                    model.addAttribute("endingPolicy", policy);
                }
            }
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
        }
        return "accountant/pages/pay-policies";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("policyForm") PayPolicyForm form,
                         BindingResult binding,
                         Principal principal,
                         Model model,
                         RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            addPageData(model, null, null);
            model.addAttribute("policyDialogOpen", true);
            model.addAttribute("error", "Check the highlighted fields and try again.");
            return "accountant/pages/pay-policies";
        }
        try {
            service.create(form, principal.getName());
            redirect.addFlashAttribute("ok", "Pay policy created.");
            return "redirect:/payroll/policies";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            addPageData(model, null, null);
            model.addAttribute("policyDialogOpen", true);
            model.addAttribute("error", ex.getMessage());
            return "accountant/pages/pay-policies";
        } catch (DataIntegrityViolationException ex) {
            addPageData(model, null, null);
            model.addAttribute("policyDialogOpen", true);
            model.addAttribute("error", "The policy conflicts with existing database rules. Review its dates and amounts.");
            return "accountant/pages/pay-policies";
        }
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @Valid @ModelAttribute("policyForm") PayPolicyForm form,
                         BindingResult binding,
                         Principal principal,
                         Model model,
                         RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            addPageData(model, null, null);
            model.addAttribute("editingId", id);
            model.addAttribute("error", "Check the highlighted fields and try again.");
            return "accountant/pages/pay-policies";
        }
        try {
            service.updateUnused(id, form, principal.getName());
            redirect.addFlashAttribute("ok", "Pay policy updated.");
            return "redirect:/payroll/policies";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            addPageData(model, null, null);
            model.addAttribute("editingId", id);
            model.addAttribute("error", ex.getMessage());
            return "accountant/pages/pay-policies";
        } catch (DataIntegrityViolationException ex) {
            addPageData(model, null, null);
            model.addAttribute("editingId", id);
            model.addAttribute("error", "The policy conflicts with existing database rules. Review its dates and amounts.");
            return "accountant/pages/pay-policies";
        }
    }

    @PostMapping("/{id}/end")
    public String end(@PathVariable Long id,
                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate effectiveTo,
                      Principal principal,
                      RedirectAttributes redirect) {
        try {
            service.endUsedPolicy(id, effectiveTo, principal.getName());
            redirect.addFlashAttribute("ok", "Policy end date saved.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            redirect.addAttribute("end", id);
        } catch (DataIntegrityViolationException ex) {
            redirect.addFlashAttribute("error", "The end date conflicts with an existing policy.");
            redirect.addAttribute("end", id);
        }
        return "redirect:/payroll/policies";
    }

    private void addPageData(Model model, StaffType staffType, PolicyEffectivity effectivity) {
        model.addAttribute("policies", service.list(staffType, effectivity));
        model.addAttribute("staffTypes", List.of(StaffType.DRIVER, StaffType.DELIVERY));
        model.addAttribute("bonusMetrics", BonusMetric.values());
        model.addAttribute("allowanceModes", AllowanceMode.values());
        model.addAttribute("effectivities", PolicyEffectivity.values());
        model.addAttribute("selectedStaffType", staffType);
        model.addAttribute("selectedEffectivity", effectivity);
        model.addAttribute("pageTitle", "Pay policies");
        model.addAttribute("activeMenu", "acc-payroll");
        model.addAttribute("breadcrumbs", List.of(
                BreadcrumbItem.link("Finance", "/finance"),
                BreadcrumbItem.current("Pay policies")));
        model.addAttribute("payrollSection", "policies");
    }

    private static PayPolicyForm toForm(PayPolicy policy) {
        PayPolicyForm form = new PayPolicyForm();
        form.setStaffType(policy.getStaffType());
        form.setEffectiveFrom(policy.getEffectiveFrom());
        form.setEffectiveTo(policy.getEffectiveTo());
        form.setPerOrderAmount(policy.getPerOrderAmount());
        form.setPerTripAmount(policy.getPerTripAmount());

        Map<String, Object> bonus = policy.getBonusRule();
        if (bonus != null) {
            Object rawMetrics = bonus.get("metrics");
            if (rawMetrics instanceof List<?> values) {
                form.setBonusMetrics(values.stream()
                        .map(value -> BonusMetric.valueOf(String.valueOf(value))).toList());
            } else if (bonus.get("metric") != null) {
                form.setBonusMetrics(List.of(BonusMetric.valueOf(String.valueOf(bonus.get("metric")))));
            }
            form.setBonusThreshold(number(bonus.get("minimum")).intValue());
            form.setBonusAmount(number(bonus.get("amount")));
        }

        Map<String, Object> allowance = policy.getAllowanceRule();
        if (allowance != null) {
            form.setAllowanceMode(AllowanceMode.valueOf(String.valueOf(allowance.get("mode"))));
            form.setAllowanceAmount(number(allowance.get("amount")));
        }

        Map<String, Object> penalty = policy.getPenaltyRule();
        if (penalty != null) {
            form.setPenaltyFailAmount(number(penalty.get(ItemType.PENALTY_FAIL.name())));
            form.setPenaltyLateAmount(number(penalty.get(ItemType.PENALTY_LATE.name())));
            form.setPenaltyViolationAmount(number(penalty.get(ItemType.PENALTY_VIOLATION.name())));
            form.setPenaltyFailEnabled(form.getPenaltyFailAmount() != null);
            form.setPenaltyLateEnabled(form.getPenaltyLateAmount() != null);
            form.setPenaltyViolationEnabled(form.getPenaltyViolationAmount() != null);
        }
        return form;
    }

    private static BigDecimal number(Object value) {
        return value == null ? null : new BigDecimal(value.toString());
    }
}
