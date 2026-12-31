package com.example.logistics.admin.controller;

import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.common.ui.PaginationView;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.pricing.service.ContractPriceScheduleService;
import com.example.logistics.pricing.service.PriceTableService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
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
import java.util.List;

@Controller
@RequestMapping("/contracts")
@RequiredArgsConstructor
public class ContractPricingController {
    private final ContractPriceScheduleService schedules;
    private final PriceTableService priceTables;

    @GetMapping
    public String list(@RequestParam(required = false) Long contractId,
                       @RequestParam(defaultValue = "") String q,
                       @RequestParam(required = false) String status,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "20") int size,
                       Model model) {
        if (contractId != null) {
            return "redirect:/contracts/" + contractId;
        }
        ContractStatus parsedStatus = parseStatus(status);
        Page<Contract> contractPage = schedules.searchContracts(q, parsedStatus, page, size);
        String query = q == null ? "" : q.trim();
        model.addAttribute("contractPage", contractPage);
        model.addAttribute("query", query);
        model.addAttribute("statusFilter", parsedStatus != null ? parsedStatus.name() : "");
        model.addAttribute("statuses", ContractStatus.values());
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("paging", PaginationView.of(
                contractPage,
                "contracts",
                "/contracts",
                PaginationView.filters("q", query.isEmpty() ? null : query,
                        "status", parsedStatus != null ? parsedStatus.name() : null)
        ));
        return "admin/pages/contract-pricing";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Contract selected = schedules.getContract(id);
        model.addAttribute("selected", selected);
        model.addAttribute("priceTables", priceTables.listAll().stream()
                .filter(table -> table.getStatus() == PriceStatus.ACTIVE).toList());
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("breadcrumbs", List.of(
                BreadcrumbItem.link("Contracts", "/contracts"),
                BreadcrumbItem.current(selected.getContractNo())
        ));
        return "admin/pages/contract-pricing-detail";
    }

    @PostMapping("/{id}/price-draft")
    public String saveDraft(@PathVariable Long id,
                            @RequestParam Long priceTableId,
                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                            @RequestParam BigDecimal discountPct,
                            @RequestParam(required = false) String documentRef,
                            RedirectAttributes redirect) {
        return Forms.submit(redirect, "/contracts/" + id,
                () -> schedules.saveNextDraft(id, priceTableId, startDate, discountPct, documentRef));
    }

    @PostMapping("/{id}/price-confirm")
    public String confirm(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        return Forms.submit(redirect, "/contracts/" + id,
                () -> schedules.confirmNextPrice(id, principal.getName()));
    }

    private static ContractStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ContractStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
