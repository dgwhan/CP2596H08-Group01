package com.example.logistics.accountant.controller;

import com.example.logistics.order.service.PriceTableAlert;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class AccountantController {
    private final PriceTableAlert priceAlerts;

    @GetMapping("/finance")
    public String overview(Model model) {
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
