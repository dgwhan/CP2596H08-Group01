package com.example.logistics.pricing.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.pricing.service.ContractPriceScheduleService;
import com.example.logistics.pricing.service.PriceTableService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/price-table-list/{id}/expire")
@RequiredArgsConstructor
public class PriceTableExpiryController {
    private final PriceTableService tables;
    private final ContractPriceScheduleService contracts;

    @GetMapping
    public String confirm(@PathVariable Long id, Model model) {
        model.addAttribute("table", tables.getById(id));
        model.addAttribute("impacts", contracts.impacts(id));
        return "accountant/pages/price-table-expire";
    }

    @PostMapping
    public String expire(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean confirmed,
                         RedirectAttributes redirect) {
        if (!confirmed) return "redirect:/price-table-list/" + id + "/expire";
        return Forms.submit(redirect, "/price-table-list/" + id, () -> tables.expire(id));
    }
}
