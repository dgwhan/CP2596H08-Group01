package com.example.logistics.accountant.controller;

import com.example.logistics.order.service.PriceTableAlert;
import com.example.logistics.accountant.service.FinanceOverviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Controller
@RequiredArgsConstructor
public class AccountantController {
    private final PriceTableAlert priceAlerts;
    private final FinanceOverviewService financeOverview;

    @GetMapping("/finance")
    public String overview(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                           @RequestParam(required = false) Long region,
                           @RequestParam(required = false) String service,
                           Model model) {
        model.addAttribute("dashboard", financeOverview.load(from, to, region, service));
        model.addAttribute("priceAlerts", priceAlerts.recent());
        return "accountant/pages/overview";
    }

    @GetMapping("/cod")
    public String cod() {
        return "redirect:/accountant/cod/staff";
    }

    @GetMapping("/payroll")
    public String payroll(Model model) {
        return "redirect:/payroll/periods";
    }

    private String placeholder(Model model, String title, String active, String description) {
        model.addAttribute("pageTitle", title);
        model.addAttribute("activeMenu", active);
        model.addAttribute("description", description);
        return "accountant/pages/module-placeholder";
    }
}
