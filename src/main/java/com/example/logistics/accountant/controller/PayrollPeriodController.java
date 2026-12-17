package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.PayrollPeriodForm;
import com.example.logistics.accountant.dto.PayrollPeriodDetail;
import com.example.logistics.accountant.dto.PayrollPeriodRow;
import com.example.logistics.accountant.service.PayrollPeriodService;
import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.entities.StaffProfile;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.io.IOException;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Comparator;

@Controller
@RequestMapping("/payroll/periods")
@RequiredArgsConstructor
public class PayrollPeriodController {
    private final PayrollPeriodService service;

    @GetMapping
    public String index(@RequestParam(required = false) PayrollStatus status,
                        @RequestParam(required = false) String type,
                        Model model) {
        if (!model.containsAttribute("periodForm")) model.addAttribute("periodForm", new PayrollPeriodForm());
        addPageData(model, status, type);
        return "accountant/pages/payroll-periods";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            PayrollPeriodDetail detail = service.detail(id);
            model.addAttribute("detail", detail);
            model.addAttribute("pageTitle", "Payroll period details");
            model.addAttribute("activeMenu", "acc-payroll");
            model.addAttribute("breadcrumbs", java.util.List.of(
                    BreadcrumbItem.link("Finance", "/finance"),
                    BreadcrumbItem.link("Payroll periods", "/payroll/periods"),
                    BreadcrumbItem.current("Period #" + id)));
            model.addAttribute("payrollSection", "periods");
            return "accountant/pages/payroll-period-detail";
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/payroll/periods";
        }
    }

    @GetMapping(value = "/{id}/export.csv", produces = "text/csv")
    public void exportCsv(@PathVariable Long id, HttpServletResponse response) throws IOException {
        PayrollPeriodDetail detail = service.detail(id);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=payroll-period-" + id + ".csv");
        var writer = response.getWriter();
        writer.write('\uFEFF');
        writer.write("Staff,Staff type,Orders,Trips,Order pay,Trip pay,Bonus,Allowance,Penalties,COD deduction,Net pay\r\n");
        boolean calculated = detail.period().getCalculatedAt() != null;
        for (var entry : detail.lines()) {
            var line = entry.line();
            writer.write(csv(line.getStaff().getUser().getEmail()) + ",");
            writer.write(csv(line.getStaff().getStaffType().getLabel()) + ",");
            writer.write(calculated ? Long.toString(entry.orderCount()) : ""); writer.write(',');
            writer.write(calculated ? Long.toString(entry.tripCount()) : ""); writer.write(',');
            writer.write(calculated ? csv(line.getOrderAmount().toPlainString()) : ""); writer.write(',');
            writer.write(calculated ? csv(line.getTripAmount().toPlainString()) : ""); writer.write(',');
            writer.write(calculated ? csv(line.getBonusAmount().toPlainString()) : ""); writer.write(',');
            writer.write(calculated ? csv(line.getAllowanceAmount().toPlainString()) : ""); writer.write(',');
            writer.write(calculated ? csv(line.getPenaltyAmount().toPlainString()) : ""); writer.write(',');
            writer.write(calculated ? csv(line.getCodDebtDeduct().toPlainString()) : ""); writer.write(',');
            writer.write(calculated ? csv(line.getNetPay().toPlainString()) : "");
            writer.write("\r\n");
        }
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
            service.open(form, principal.getName());
            redirect.addFlashAttribute("ok", "Draft payroll period opened.");
            return "redirect:/payroll/periods";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            addPageData(model, null, null);
            model.addAttribute("formError", ex.getMessage());
            return "accountant/pages/payroll-periods";
        }
    }

    private void addPageData(Model model, PayrollStatus status, String type) {
        java.util.Set<com.example.logistics.entities.enums.StaffType> staffTypesWithPolicies = service.staffTypesWithPolicies();
        java.util.List<PayrollPeriodRow> allPeriodRows = service.listRows();
        java.util.List<PayrollPeriodRow> periodRows = allPeriodRows.stream()
                .filter(row -> status == null || row.period().getStatus() == status)
                .filter(row -> type == null || type.isBlank() || row.period().getPeriodType().equalsIgnoreCase(type))
                .toList();
        model.addAttribute("periods", periodRows);
        model.addAttribute("hasAnyPeriods", !allPeriodRows.isEmpty());
        model.addAttribute("periodCount", periodRows.size());
        model.addAttribute("staffCount", periodRows.stream().mapToLong(PayrollPeriodRow::staffCount).sum());
        model.addAttribute("uncalculatedCount", periodRows.stream().filter(row -> row.period().getCalculatedAt() == null).count());
        model.addAttribute("netPayTotal", periodRows.stream().filter(row -> row.period().getCalculatedAt() != null)
                .map(PayrollPeriodRow::totalNetPay).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add));
        model.addAttribute("staffCandidates", service.candidates().stream()
                .sorted(Comparator.comparing(StaffProfile::getStaffType).thenComparing(s -> s.getUser().getEmail()))
                .toList());
        model.addAttribute("staffTypesWithPolicies", staffTypesWithPolicies);
        model.addAttribute("hasDriverPolicy", staffTypesWithPolicies.contains(com.example.logistics.entities.enums.StaffType.DRIVER));
        model.addAttribute("hasShipperPolicy", staffTypesWithPolicies.contains(com.example.logistics.entities.enums.StaffType.SHIPPER));
        model.addAttribute("canOpenPeriod", !staffTypesWithPolicies.isEmpty());
        model.addAttribute("periodTypes", PayrollPeriodForm.PeriodType.values());
        model.addAttribute("periodStatuses", java.util.List.of(PayrollStatus.DRAFT, PayrollStatus.CLOSED,
                PayrollStatus.PAID, PayrollStatus.CANCELLED));
        model.addAttribute("selectedPeriodStatus", status);
        model.addAttribute("selectedPeriodType", type);
        model.addAttribute("activeMenu", "acc-payroll");
        model.addAttribute("breadcrumbs", java.util.List.of(
                BreadcrumbItem.link("Finance", "/finance"),
                BreadcrumbItem.current("Payroll periods")));
        model.addAttribute("payrollSection", "periods");
    }

    private static String csv(String value) {
        String safe = value == null ? "" : value;
        if (!safe.isEmpty() && "=+-@\t".indexOf(safe.charAt(0)) >= 0) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
