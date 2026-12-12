package com.example.logistics.accountant.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AccountantController {

    @GetMapping("/finance")
    public String overview() {
        return "accountant/pages/overview";
    }

    @GetMapping("/cod")
    public String cod(Model model) {
        return placeholder(model, "COD and settlement", "acc-cod",
                "COD settlement tools will appear here once this module is built.");
    }

    @GetMapping("/receivables")
    public String receivables(Model model) {
        return placeholder(model, "Receivables", "acc-receivables",
                "Receivables tools will appear here once this module is built.");
    }

    @GetMapping("/payroll")
    public String payroll(Model model) {
        return placeholder(model, "Payroll", "acc-payroll",
                "Payroll tools will appear here once this module is built.");
    }

    @GetMapping("/bank-verifications")
    public String bankVerifications(Model model) {
        return placeholder(model, "Bank verification", "acc-bank",
                "Bank verification tools will appear here once this module is built.");
    }

    private String placeholder(Model model, String title, String active, String description) {
        model.addAttribute("pageTitle", title);
        model.addAttribute("activeMenu", active);
        model.addAttribute("description", description);
        return "accountant/pages/module-placeholder";
    }
}
