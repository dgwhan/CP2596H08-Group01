package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.ConfirmDebtCommand;
import com.example.logistics.accountant.dto.CodDebtRow;
import com.example.logistics.accountant.dto.DebtPaymentCommand;
import com.example.logistics.accountant.exception.CodDebtException;
import com.example.logistics.accountant.service.CodDebtService;
import com.example.logistics.common.ui.PaginationView;
import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.entities.enums.DebtStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Controller
@RequiredArgsConstructor
public class CodDebtController {
    private static final int PAGE_SIZE = 20;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final CodDebtService service;

    @GetMapping("/accountant/cod/debts")
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String status,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        String selectedStatus = Arrays.stream(DebtStatus.values()).anyMatch(s -> s.name().equals(status)) ? status : "";
        String query = keyword == null ? "" : keyword.trim();
        var debts = service.search(query, selectedStatus, PageRequest.of(Math.max(0, page), PAGE_SIZE));
        var rows = debts.map(debt -> CodDebtRow.from(debt, LocalDate.now(BUSINESS_ZONE)));
        model.addAttribute("debts", rows);
        model.addAttribute("keyword", query);
        model.addAttribute("status", selectedStatus);
        model.addAttribute("statuses", DebtStatus.values());
        model.addAttribute("pagination", PaginationView.of(rows, "COD debts", "/accountant/cod/debts",
                PaginationView.filters("keyword", query, "status", selectedStatus)));
        model.addAttribute("activeMenu", "acc-cod-debts");
        return "accountant/pages/cod-debt-list";
    }

    @GetMapping("/accountant/cod/debts/{id}")
    public String detail(@PathVariable Long id, Model model) {
        try {
            var debt = service.get(id);
            model.addAttribute("debt", debt);
            model.addAttribute("payments", service.payments(id));
            model.addAttribute("ageDays", Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(
                    debt.getCreatedAt().atZone(BUSINESS_ZONE).toLocalDate(), LocalDate.now(BUSINESS_ZONE))));
            model.addAttribute("today", LocalDate.now(BUSINESS_ZONE));
            model.addAttribute("activeMenu", "acc-cod-debts");
            model.addAttribute("breadcrumbs", java.util.List.of(
                    BreadcrumbItem.link("Staff debts", "/accountant/cod/debts"),
                    BreadcrumbItem.current("Debt #" + debt.getId())));
            return "accountant/pages/cod-debt-detail";
        } catch (CodDebtException e) { throw new ResponseStatusException(NOT_FOUND, e.getMessage()); }
    }

    @PostMapping("/accountant/cod/debts/{id}/confirm")
    public String confirm(@PathVariable Long id, @RequestParam(required = false) String decisionNo,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate decisionDate,
                          Principal principal, RedirectAttributes flash) {
        try {
            service.confirm(new ConfirmDebtCommand(id, decisionNo, decisionDate), principal.getName());
            flash.addFlashAttribute("message", "COD debt confirmed.");
        } catch (CodDebtException e) { flash.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/accountant/cod/debts/" + id;
    }

    @PostMapping("/accountant/cod/debts/{id}/payments")
    public String payment(@PathVariable Long id, @RequestParam BigDecimal amount,
                          @RequestParam(required = false) String note,
                          Principal principal, RedirectAttributes flash) {
        try {
            service.recordPayment(new DebtPaymentCommand(id, amount, note), principal.getName());
            flash.addFlashAttribute("message", "COD debt payment recorded.");
        } catch (CodDebtException e) { flash.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/accountant/cod/debts/" + id;
    }
}
