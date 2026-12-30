package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.PayrollPeriodForm;
import com.example.logistics.accountant.dto.PayrollPeriodDetail;
import com.example.logistics.accountant.dto.PayrollLineItemPage;
import com.example.logistics.accountant.dto.PayrollStaffDetail;
import com.example.logistics.accountant.dto.PayrollPeriodListView;
import com.example.logistics.accountant.dto.PayLineRequest;
import com.example.logistics.accountant.service.PayrollAdjustmentService;
import com.example.logistics.accountant.service.PayrollPeriodQueryService;
import com.example.logistics.accountant.service.PayrollCalculationService;
import com.example.logistics.accountant.service.PayrollPaymentService;
import com.example.logistics.accountant.service.PayrollLifecycleService;
import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.entities.enums.PayrollStatus;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import jakarta.servlet.http.HttpServletResponse;

@Controller
@RequestMapping("/payroll/periods")
@RequiredArgsConstructor
public class PayrollPeriodController {
    private final PayrollPeriodQueryService service;
    private final PayrollCalculationService calculation;
    private final PayrollAdjustmentService adjustmentService;
    private final PayrollPaymentService paymentService;
    private final PayrollLifecycleService lifecycle;

    @GetMapping
    public String index(@RequestParam(required = false) PayrollStatus status,
            @RequestParam(required = false) String type,
            Model model, Principal principal) {
        lifecycle.ensureCurrentMonthPeriods(principal.getName());
        model.addAttribute("latePayrollWork", service.lateRecordedWork());
        if (!model.containsAttribute("periodForm"))
            model.addAttribute("periodForm", new PayrollPeriodForm());
        addPageData(model, status, type);
        return "accountant/pages/payroll-periods";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            try {
                model.addAttribute("missingPolicyWork", calculation.refresh(id));
            } catch (IllegalArgumentException ex) {
                model.addAttribute("error", ex.getMessage()); // e.g. no pay policy for a date
            }
            PayrollPeriodDetail detail = service.detail(id);
            model.addAttribute("detail", detail);
            model.addAttribute("canClosePeriod", service.canClosePeriod(detail.period()));
            model.addAttribute("closedSourcePeriods", adjustmentService.listClosedSourcePeriods(id));
            model.addAttribute("pageTitle", "Payroll period details");
            model.addAttribute("activeMenu", "acc-payroll-periods");
            model.addAttribute("breadcrumbs", java.util.List.of(
                    BreadcrumbItem.link("Payroll periods", "/payroll/periods"),
                    BreadcrumbItem.current("Period #" + id)));
            return "accountant/pages/payroll-period-detail";
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/payroll/periods";
        }
    }

    @GetMapping("/{id}/lines/{lineId}")
    public String lineDetail(@PathVariable Long id, @PathVariable Long lineId,
            Model model, RedirectAttributes redirect) {
        try {
            try {
                model.addAttribute("missingPolicyWork", calculation.refresh(id));
            } catch (IllegalArgumentException ex) {
                model.addAttribute("error", ex.getMessage());
            }
            PayrollStaffDetail staffDetail = service.lineDetail(id, lineId);
            var staff = staffDetail.lineDetail().line().getStaff();
            String staffLabel = staff.getFullName() != null && !staff.getFullName().isBlank()
                    ? staff.getFullName()
                    : staff.getUser().getEmail();
            model.addAttribute("staffDetail", staffDetail);
            model.addAttribute("closedSourcePeriods", adjustmentService.listClosedSourcePeriods(id));
            model.addAttribute("pageTitle", "Staff payroll details");
            model.addAttribute("activeMenu", "acc-payroll-periods");
            model.addAttribute("breadcrumbs", java.util.List.of(
                    BreadcrumbItem.link("Payroll periods", "/payroll/periods"),
                    BreadcrumbItem.link("Period #" + id, "/payroll/periods/" + id),
                    BreadcrumbItem.current(staffLabel)));
            return "accountant/pages/payroll-line-detail";
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/payroll/periods/" + id;
        }
    }

    @GetMapping(value = "/{id}/lines/{lineId}/items", produces = "application/json")
    @ResponseBody
    public PayrollLineItemPage lineItems(@PathVariable Long id,
                                         @PathVariable Long lineId,
                                         @RequestParam(defaultValue = "ORDER") String category,
                                         @RequestParam(defaultValue = "") String q,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return service.lineItemsPage(id, lineId, category, q, page, size);
    }

    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        try {
            lifecycle.cancel(id, principal.getName());
            redirect.addFlashAttribute("ok", "Payroll period cancelled.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/payroll/periods/" + id;
    }

    @PostMapping("/{id}/close")
    public String close(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        try {
            lifecycle.close(id, principal.getName());
            redirect.addFlashAttribute("ok", "Payroll period closed.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/payroll/periods/" + id;
    }

    @PostMapping("/{id}/lines/{lineId}/pay")
    public String payLine(@PathVariable Long id, @PathVariable Long lineId,
            @Valid @ModelAttribute PayLineRequest request, BindingResult binding,
            @RequestParam(defaultValue = "period") String returnTo,
            Principal principal, RedirectAttributes redirect) {
        String target = "line".equals(returnTo)
                ? "redirect:/payroll/periods/" + id + "/lines/" + lineId
                : "redirect:/payroll/periods/" + id;
        if (binding.hasErrors()) {
            redirect.addFlashAttribute("error", "Enter a valid payment date, method, and reference.");
            return target;
        }
        try {
            paymentService.payLine(id, lineId, request, principal.getName());
            redirect.addFlashAttribute("ok", "Payment confirmed.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return target;
    }

    @PostMapping("/{id}/lines/{lineId}/adjustments")
    public String addAdjustment(@PathVariable Long id, @PathVariable Long lineId,
            @RequestParam java.math.BigDecimal amount,
            @RequestParam String reason,
            @RequestParam(required = false) Long sourcePeriodId,
            @RequestParam(defaultValue = "period") String returnTo,
            Principal principal, RedirectAttributes redirect) {
        try {
            adjustmentService.addAdjustment(id, lineId, amount, reason, sourcePeriodId, principal.getName());
            redirect.addFlashAttribute("ok", "Adjustment added.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "line".equals(returnTo)
                ? "redirect:/payroll/periods/" + id + "/lines/" + lineId
                : "redirect:/payroll/periods/" + id;
    }

    @PostMapping("/{id}/lines/{lineId}/adjustments/{adjustmentId}/delete")
    public String deleteAdjustment(@PathVariable Long id, @PathVariable Long lineId,
            @PathVariable Long adjustmentId,
            @RequestParam(defaultValue = "period") String returnTo,
            Principal principal, RedirectAttributes redirect) {
        try {
            adjustmentService.deleteAdjustment(id, lineId, adjustmentId, principal.getName());
            redirect.addFlashAttribute("ok", "Adjustment removed.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "line".equals(returnTo)
                ? "redirect:/payroll/periods/" + id + "/lines/" + lineId
                : "redirect:/payroll/periods/" + id;
    }

    @GetMapping(value = "/{id}/export.csv", produces = "text/csv")
    public void exportCsv(@PathVariable Long id, HttpServletResponse response) throws java.io.IOException {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=payroll-period-" + id + ".csv");
        var writer = response.getWriter();
        writer.write(service.exportCsv(id));
        writer.flush();
    }

    @PostMapping
    public String open(@Valid @ModelAttribute("periodForm") PayrollPeriodForm form,
            BindingResult binding, Principal principal, Model model,
            RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            addPageData(model, null, null);
            model.addAttribute("formError", "Enter valid dates and select at least one staff member.");
            return "accountant/pages/payroll-periods";
        }
        try {
            lifecycle.open(form, principal.getName());
            redirect.addFlashAttribute("ok", "Draft payroll period opened.");
            return "redirect:/payroll/periods";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            addPageData(model, null, null);
            model.addAttribute("formError", ex.getMessage());
            return "accountant/pages/payroll-periods";
        }
    }

    private void addPageData(Model model, PayrollStatus status, String type) {
        PayrollPeriodListView view = service.listView(status, type);
        model.addAttribute("periods", view.periods());
        model.addAttribute("hasAnyPeriods", view.hasAnyPeriods());
        model.addAttribute("periodCount", view.periodCount());
        model.addAttribute("staffCount", view.staffCount());
        model.addAttribute("uncalculatedCount", view.uncalculatedCount());
        model.addAttribute("netPayTotal", view.netPayTotal());
        model.addAttribute("staffTypesWithPolicies", view.staffTypesWithPolicies());
        model.addAttribute("hasDriverPolicy",
                view.staffTypesWithPolicies().contains(com.example.logistics.entities.enums.StaffType.DRIVER));
        model.addAttribute("hasShipperPolicy",
                view.staffTypesWithPolicies().contains(com.example.logistics.entities.enums.StaffType.DELIVERY));
        model.addAttribute("canOpenPeriod", !view.staffTypesWithPolicies().isEmpty());
        model.addAttribute("periodTypes", PayrollPeriodForm.PeriodType.values());
        model.addAttribute("periodStatuses", java.util.List.of(PayrollStatus.DRAFT, PayrollStatus.CLOSED,
                PayrollStatus.PAID, PayrollStatus.CANCELLED));
        model.addAttribute("selectedPeriodStatus", status);
        model.addAttribute("selectedPeriodType", type);
        model.addAttribute("activeMenu", "acc-payroll-periods");
    }

}
