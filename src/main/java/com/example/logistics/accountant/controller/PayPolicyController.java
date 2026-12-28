package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.PayPolicyForm;
import com.example.logistics.accountant.dto.PayPolicyForm.AllowanceMode;
import com.example.logistics.accountant.dto.PayPolicyForm.BonusMetric;
import com.example.logistics.accountant.dto.PayPolicyListItem;
import com.example.logistics.accountant.dto.PolicyEffectivity;
import com.example.logistics.accountant.service.PayPolicyService;
import com.example.logistics.accountant.service.PayPolicyFormService;
import com.example.logistics.entities.PayPolicy;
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

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/payroll/policies")
@RequiredArgsConstructor
public class PayPolicyController {
    private final PayPolicyService service;
    private final PayPolicyFormService formService;

    @GetMapping
    public String list(@RequestParam(required = false) StaffType staffType,
                       @RequestParam(required = false) PolicyEffectivity effectivity,
                       @RequestParam(required = false) Long edit,
                       @RequestParam(required = false) Long end,
                       Model model) {
        if (!model.containsAttribute("policyForm")) model.addAttribute("policyForm", formService.newForm());
        addPageData(model, staffType, effectivity);

        try {
            if (edit != null) {
                PayPolicy policy = service.getById(edit);
                if (!service.isEditable(edit)) {
                    model.addAttribute("error", "This policy is effective or already used. Create a new policy to change future terms.");
                } else {
                    model.addAttribute("editingId", edit);
                    model.addAttribute("legacyRulesNotice", formService.hasLegacyRules(policy));
                    model.addAttribute("policyForm", formService.toForm(policy));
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

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id,
                         @RequestParam(required = false, defaultValue = "false") boolean edit,
                         Model model,
                         RedirectAttributes redirect) {
        try {
            PayPolicyListItem item = service.getDetail(id);
            model.addAttribute("item", item);
            model.addAttribute("pageTitle", "Pay policies");
            model.addAttribute("activeMenu", "acc-payroll-policies");
            if (edit) {
                if (!item.editable()) {
                    model.addAttribute("error", "This policy is effective or already used. Create a new policy to change future terms.");
                } else {
                    addFormOptions(model);
                    model.addAttribute("editingId", id);
                    model.addAttribute("legacyRulesNotice", formService.hasLegacyRules(item.policy()));
                    model.addAttribute("policyForm", formService.toForm(item.policy()));
                }
            }
            return "accountant/pages/pay-policy-detail";
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/payroll/policies";
        }
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("policyForm") PayPolicyForm form,
                         BindingResult binding,
                         @RequestParam(required = false) Long confirmEndPolicyId,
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
            service.create(form, confirmEndPolicyId, principal.getName());
            redirect.addFlashAttribute("ok", "Pay policy created.");
            return "redirect:/payroll/policies";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            addPageData(model, null, null);
            model.addAttribute("policyDialogOpen", true);
            rejectPolicyFieldError(binding, ex.getMessage());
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
                         @RequestParam(required = false) String returnTo,
                         Principal principal,
                         Model model,
                         RedirectAttributes redirect) {
        boolean backToDetail = "detail".equals(returnTo);
        if (binding.hasErrors()) {
            return updateErrorView(id, backToDetail, model, "Check the highlighted fields and try again.");
        }
        try {
            service.updateUnused(id, form, principal.getName());
            redirect.addFlashAttribute("ok", "Pay policy updated.");
            return backToDetail ? "redirect:/payroll/policies/" + id : "redirect:/payroll/policies";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            rejectPolicyFieldError(binding, ex.getMessage());
            return updateErrorView(id, backToDetail, model, ex.getMessage());
        } catch (DataIntegrityViolationException ex) {
            return updateErrorView(id, backToDetail, model,
                    "The policy conflicts with existing database rules. Review its dates and amounts.");
        }
    }

    private String updateErrorView(Long id, boolean backToDetail, Model model, String message) {
        if (backToDetail) {
            model.addAttribute("item", service.getDetail(id));
            addFormOptions(model);
            model.addAttribute("editingId", id);
            model.addAttribute("legacyRulesNotice", formService.hasLegacyRules(service.getById(id)));
            model.addAttribute("error", message);
            model.addAttribute("pageTitle", "Pay policies");
            model.addAttribute("activeMenu", "acc-payroll-policies");
            return "accountant/pages/pay-policy-detail";
        }
        addPageData(model, null, null);
        model.addAttribute("editingId", id);
        model.addAttribute("legacyRulesNotice", formService.hasLegacyRules(service.getById(id)));
        model.addAttribute("error", message);
        return "accountant/pages/pay-policies";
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

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        try {
            service.deleteUnused(id, principal.getName());
            redirect.addFlashAttribute("ok", "Pay policy deleted.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/payroll/policies";
    }

    private void addFormOptions(Model model) {
        model.addAttribute("openEndedPolicies", service.openEndedPolicies());
        model.addAttribute("staffTypes", List.of(StaffType.DRIVER, StaffType.DELIVERY));
        model.addAttribute("bonusMetrics", List.of(BonusMetric.DELIVERED_ORDERS, BonusMetric.COMPLETED_TRIPS));
        model.addAttribute("allowanceModes", List.of(AllowanceMode.FIXED_PER_PERIOD));
        model.addAttribute("legacyRulesNotice", false);
    }

    private void addPageData(Model model, StaffType staffType, PolicyEffectivity effectivity) {
        model.addAttribute("policies", service.list(staffType, effectivity));
        addFormOptions(model);
        model.addAttribute("effectivities", PolicyEffectivity.values());
        model.addAttribute("selectedStaffType", staffType);
        model.addAttribute("selectedEffectivity", effectivity);
        model.addAttribute("pageTitle", "Pay policies");
        model.addAttribute("activeMenu", "acc-payroll-policies");
    }

    private static void rejectPolicyFieldError(BindingResult binding, String message) {
        if (message == null) return;
        if (message.startsWith("Choose at least one bonus target")) {
            binding.rejectValue("bonusMetrics", "payPolicy.invalid", message);
            binding.rejectValue("bonusThreshold", "payPolicy.invalid", message);
            binding.rejectValue("bonusAmount", "payPolicy.invalid", message);
            return;
        }
        if (message.startsWith("Choose an allowance type")) {
            binding.rejectValue("allowanceMode", "payPolicy.invalid", message);
            binding.rejectValue("allowanceAmount", "payPolicy.invalid", message);
            return;
        }
        String field = switch (message) {
            case String value when value.startsWith("Staff type") -> "staffType";
            case String value when value.startsWith("Effective from") -> "effectiveFrom";
            case String value when value.startsWith("Effective to") || value.startsWith("End date") -> "effectiveTo";
            case String value when value.startsWith("Per-order") -> "perOrderAmount";
            case String value when value.startsWith("Per-trip") -> "perTripAmount";
            case String value when value.contains("bonus target") || value.startsWith("Bonuses") -> "bonusMetrics";
            case String value when value.startsWith("Bonus amount") -> "bonusAmount";
            case String value when value.startsWith("Allowance amount") -> "allowanceAmount";
            case String value when value.contains("allowance") || value.contains("Allowance") -> "allowanceMode";
            case String value when value.contains("adjustment") || value.contains("Adjustment") -> "eventAdjustments";
            default -> null;
        };
        if (field == null) binding.reject("payPolicy.invalid", message);
        else binding.rejectValue(field, "payPolicy.invalid", message);
    }

}
