package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.CodStaffDetailPage;
import com.example.logistics.accountant.service.CodRemittanceService;
import com.example.logistics.common.ui.PaginationView;
import com.example.logistics.common.ui.BreadcrumbItem;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Read-only accountant pages for staff holding pending COD. */
@Controller
@RequestMapping("/accountant/cod/staff")
@RequiredArgsConstructor
public class CodStaffController {
    private static final int PAGE_SIZE = 20;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Instant NO_CUTOFF = LocalDate.of(9999, 12, 31)
            .atStartOfDay(BUSINESS_ZONE).toInstant();

    private final CodRemittanceService remittances;

    /** Shows pending COD staff totals with optional name, code, and cutoff filters. */
    @GetMapping
    public String staffList(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate beforeDate,
                            @RequestParam(defaultValue = "oldest") String sort,
                            @RequestParam(defaultValue = "false") boolean overdueOnly,
                            @RequestParam(defaultValue = "0") int page,
                            Model model) {
        String query = keyword == null ? "" : keyword.trim();
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LocalDate selectedBefore = beforeDate == null && overdueOnly ? today : beforeDate;
        if (selectedBefore != null && selectedBefore.isAfter(today)) throw new ResponseStatusException(BAD_REQUEST, "Date cannot be in the future.");
        String selectedSort = switch (sort) { case "amount", "staff" -> sort; default -> "oldest"; };
        Instant cutoff = selectedBefore == null ? NO_CUTOFF : selectedBefore.atStartOfDay(BUSINESS_ZONE).toInstant();
        var rows = remittances.findStaffHoldingCod(query, cutoff, selectedSort,
                PageRequest.of(Math.max(0, page), PAGE_SIZE));
        model.addAttribute("staffRows", rows);
        model.addAttribute("keyword", query);
        model.addAttribute("beforeDate", selectedBefore);
        model.addAttribute("sort", selectedSort);
        model.addAttribute("today", today);
        model.addAttribute("pagination", PaginationView.of(rows, "staff members", "/accountant/cod/staff",
                PaginationView.filters("keyword", query, "beforeDate", selectedBefore, "sort", selectedSort)));
        model.addAttribute("activeMenu", "acc-cod-staff");
        return "accountant/pages/cod-staff-list";
    }

    /** Shows a staff member's pending COD page and full unfiltered totals. */
    @GetMapping("/{staffId}")
    public String staffDetail(@PathVariable Long staffId,
                              @RequestParam(required = false) String waybill,
                              @RequestParam(required = false)
                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate throughDate,
                              @RequestParam(defaultValue = "0") int page,
                              Model model) {
        LocalDate selectedDate = throughDate == null ? LocalDate.now(BUSINESS_ZONE) : throughDate;
        if (selectedDate.isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw new ResponseStatusException(BAD_REQUEST, "The remittance date cannot be in the future.");
        }
        CodStaffDetailPage detail;
        try {
            detail = remittances.findPending(staffId, waybill, selectedDate,
                    PageRequest.of(Math.max(0, page), PAGE_SIZE));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(NOT_FOUND);
        }
        model.addAttribute("staff", detail.staff());
        model.addAttribute("orders", detail.orders());
        model.addAttribute("pendingCount", detail.pendingCount());
        model.addAttribute("overdueCount", remittances.countOverdue(staffId, selectedDate));
        model.addAttribute("pendingTotal", remittances.sumPending(staffId, selectedDate));
        model.addAttribute("waybill", waybill == null ? "" : waybill.trim());
        model.addAttribute("throughDate", selectedDate);
        model.addAttribute("today", LocalDate.now(BUSINESS_ZONE));
        model.addAttribute("pagination", PaginationView.of(detail.orders(), "COD orders",
                "/accountant/cod/staff/" + staffId,
                PaginationView.filters("waybill", waybill == null ? "" : waybill.trim(),
                        "throughDate", selectedDate)));
        model.addAttribute("activeMenu", "acc-cod-staff");
        model.addAttribute("breadcrumbs", java.util.List.of(
                BreadcrumbItem.link("Staff holding COD", "/accountant/cod/staff"),
                BreadcrumbItem.current(detail.staff().getEmployeeCode())));
        return "accountant/pages/cod-staff-detail";
    }
}
