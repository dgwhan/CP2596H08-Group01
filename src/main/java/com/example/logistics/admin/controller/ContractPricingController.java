package com.example.logistics.admin.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.Contract;
import com.example.logistics.pricing.service.ContractPriceScheduleService;
import com.example.logistics.pricing.service.PriceTableService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;

@Controller
@RequestMapping("/contracts")
@RequiredArgsConstructor
public class ContractPricingController {
    private final ContractPriceScheduleService schedules;
    private final PriceTableService priceTables;

    @GetMapping
    public String list(@RequestParam(required = false) Long contractId, Model model) {
        var contracts = schedules.listContracts();
        model.addAttribute("contracts", contracts);
        model.addAttribute("priceTables", priceTables.listAll());
        Contract selected = contracts.stream()
                .filter(contract -> contract.getId().equals(contractId))
                .findFirst().orElse(contracts.isEmpty() ? null : contracts.getFirst());
        model.addAttribute("selected", selected);
        model.addAttribute("today", LocalDate.now());
        return "admin/pages/contract-pricing";
    }

    @PostMapping("/{id}/price-draft")
    public String saveDraft(@PathVariable Long id,
                            @RequestParam Long priceTableId,
                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                            @RequestParam BigDecimal discountPct,
                            @RequestParam(required = false) String documentRef,
                            RedirectAttributes redirect) {
        return Forms.submit(redirect, "/contracts?contractId=" + id,
                () -> schedules.saveNextDraft(id, priceTableId, startDate, discountPct, documentRef));
    }

    @PostMapping("/{id}/price-confirm")
    public String confirm(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        return Forms.submit(redirect, "/contracts?contractId=" + id,
                () -> schedules.confirmNextPrice(id, principal.getName()));
    }
}
