package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.RemittanceCommand;
import com.example.logistics.accountant.dto.CodRemittanceOrderRow;
import com.example.logistics.accountant.exception.CodChangedException;
import com.example.logistics.accountant.exception.InvalidAmountException;
import com.example.logistics.accountant.exception.NoPendingCodException;
import com.example.logistics.accountant.repository.CodRemittanceRepository;
import com.example.logistics.accountant.repository.CodCollectionRepository;
import com.example.logistics.accountant.service.CodRemittanceService;
import com.example.logistics.common.ui.PaginationView;
import com.example.logistics.common.ui.MoneyDisplay;
import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.entities.CodRemittance;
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
import java.text.NumberFormat;
import java.util.Locale;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Controller
@RequiredArgsConstructor
public class CodRemittanceController {
        private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
        private final CodRemittanceService service;
        private final CodRemittanceRepository remittances;
        private final CodCollectionRepository codCollections;

        @GetMapping("/accountant/cod/remittances")
        public String list(@RequestParam(required = false) String keyword,
                        @RequestParam(defaultValue = "0") int page, Model model) {
                String query = keyword == null ? "" : keyword.trim();
                var rows = remittances.search(query, PageRequest.of(Math.max(0, page), 20));
                model.addAttribute("remittances", rows);
                model.addAttribute("keyword", query);
                model.addAttribute("pagination", PaginationView.of(rows, "remittances", "/accountant/cod/remittances",
                                PaginationView.filters("keyword", query)));
                model.addAttribute("activeMenu", "acc-cod-remittances");
                return "accountant/pages/cod-remittance-list";
        }

        @GetMapping("/accountant/cod/staff/{staffId}/remittance")
        public String form(@PathVariable Long staffId,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate businessDate,
                        @RequestParam(defaultValue = "0") int page, Model model) {
                LocalDate date = businessDate == null ? today() : businessDate;
                checkDate(date);
                var detail = service.findPending(staffId, "", date, PageRequest.of(Math.max(0, page), 20));
                var expectedTotal = service.sumPending(staffId, date);
                model.addAttribute("staff", detail.staff());
                model.addAttribute("orders", detail.orders());
                model.addAttribute("pendingCount", detail.pendingCount());
                model.addAttribute("expectedTotal", expectedTotal);
                model.addAttribute("expectedTotalDisplay", MoneyDisplay.vndText(expectedTotal));
                NumberFormat vndInputFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
                vndInputFormat.setMaximumFractionDigits(2);
                vndInputFormat.setMinimumFractionDigits(0);
                model.addAttribute("expectedTotalInput", vndInputFormat.format(expectedTotal));
                model.addAttribute("businessDate", date);
                model.addAttribute("today", today());
                model.addAttribute("pagination", PaginationView.of(detail.orders(), "COD orders",
                                "/accountant/cod/staff/" + staffId + "/remittance",
                                PaginationView.filters("businessDate", date)));
                model.addAttribute("activeMenu", "acc-cod-staff");
                model.addAttribute("breadcrumbs", java.util.List.of(
                                BreadcrumbItem.link("Staff holding COD", "/accountant/cod/staff"),
                                BreadcrumbItem.link(detail.staff().getEmployeeCode(),
                                                "/accountant/cod/staff/" + staffId + "?throughDate=" + date),
                                BreadcrumbItem.current("Create remittance")));
                return "accountant/pages/cod-remittance-form";
        }

        @PostMapping("/accountant/cod/staff/{staffId}/remittance")
        public String create(@PathVariable Long staffId,
                        @RequestParam BigDecimal receivedTotal,
                        @RequestParam BigDecimal expectedShown,
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate businessDate,
                        Principal principal, RedirectAttributes flash) {
                try {
                        checkDate(businessDate);
                        CodRemittance created = service.create(
                                        new RemittanceCommand(staffId, receivedTotal, expectedShown, businessDate),
                                        principal.getName());
                        return "redirect:/accountant/cod/remittances/" + created.getId();
                } catch (NoPendingCodException | CodChangedException | InvalidAmountException
                                | IllegalArgumentException ex) {
                        flash.addFlashAttribute("error", ex.getMessage());
                        return "redirect:/accountant/cod/staff/" + staffId + "/remittance?businessDate=" + businessDate;
                }
        }

        @GetMapping("/accountant/cod/remittances/{id}")
        public String detail(@PathVariable Long id, @RequestParam(defaultValue = "0") int page, Model model) {
                CodRemittance remittance = remittances.findDetailsById(id)
                                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
                var orders = codCollections.findByRemittanceId(id, PageRequest.of(Math.max(0, page), 20))
                                .map(row -> CodRemittanceOrderRow.from(row, remittance.getBusinessDate()));
                model.addAttribute("remittance", remittance);
                model.addAttribute("orders", orders);
                model.addAttribute("pagination", PaginationView.of(orders, "COD orders",
                                "/accountant/cod/remittances/" + id, java.util.Map.of()));
                model.addAttribute("activeMenu", "acc-cod-remittances");
                model.addAttribute("breadcrumbs", java.util.List.of(
                                BreadcrumbItem.link("COD remittances", "/accountant/cod/remittances"),
                                BreadcrumbItem.current(remittance.getRemittanceNo())));
                return "accountant/pages/cod-remittance-detail";
        }

        private static LocalDate today() {
                return LocalDate.now(BUSINESS_ZONE);
        }

        private static void checkDate(LocalDate date) {
                if (date == null || date.isAfter(today()))
                        throw new ResponseStatusException(BAD_REQUEST, "The remittance date cannot be in the future.");
        }
}
