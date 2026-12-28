package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.StatementLineRow;
import com.example.logistics.accountant.dto.StatementListRow;
import com.example.logistics.accountant.dto.AdjustmentCommand;
import com.example.logistics.accountant.dto.TransferCommand;
import com.example.logistics.accountant.exception.StatementDraftException;
import com.example.logistics.accountant.repository.ReconciliationStatementRepository;
import com.example.logistics.accountant.repository.StatementLineRepository;
import com.example.logistics.accountant.service.StatementDraftService;
import com.example.logistics.accountant.service.StatementCloseService;
import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.common.ui.PaginationView;
import com.example.logistics.entities.enums.StatementLineType;
import com.example.logistics.entities.enums.StatementStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.security.Principal;
import java.util.Arrays;
import java.util.List;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Controller
@RequiredArgsConstructor
public class StatementDraftController {
    private final StatementDraftService service;
    private final StatementCloseService closeService;
    private final ReconciliationStatementRepository statements;
    private final StatementLineRepository lines;

    @GetMapping("/accountant/settlements")
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String status,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        String query = keyword == null ? "" : keyword.trim();
        String state = status == null ? "" : status.trim();
        var result = statements.search(query, state, fromDate == null ? LocalDate.of(1, 1, 1) : fromDate,
                PageRequest.of(Math.max(0, page), 20));
        var rows = result.map(StatementListRow::from);
        model.addAttribute("statements", rows);
        model.addAttribute("keyword", query);
        model.addAttribute("status", state);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("statuses", StatementStatus.values());
        model.addAttribute("pagination", PaginationView.of(rows, "statements", "/accountant/settlements",
                PaginationView.filters("keyword", query, "status", state, "fromDate", fromDate)));
        model.addAttribute("activeMenu", "acc-settlements");
        return "accountant/pages/statement-list";
    }

    @GetMapping("/accountant/settlements/contracts/search")
    @ResponseBody
    public List<StatementDraftService.ContractChoice> searchContracts(@RequestParam Long customerId,
                                                                       @RequestParam String q) {
        return service.searchContracts(customerId, q);
    }

    @GetMapping("/accountant/settlements/senders/search")
    @ResponseBody
    public List<StatementDraftService.SenderChoice> searchSenders(@RequestParam String q) {
        return service.searchSenders(q);
    }

    @PostMapping("/accountant/settlements/drafts")
    public String createManualDraft(@RequestParam(required = false) Long customerId,
                                    @RequestParam(required = false) Long contractId,
                                    @RequestParam(required = false) String periodMonth,
                                    RedirectAttributes flash) {
        try {
            var created = service.create(customerId, contractId, periodMonth);
            flash.addFlashAttribute("message", String.format("Draft created as %s.", StatementListRow.no(created.getId())));
            return String.format("redirect:/accountant/settlements/%s", created.getId());
        } catch (StatementDraftException ex) {
            flash.addFlashAttribute("draftError", ex.getMessage());
            flash.addFlashAttribute("reopenDraftDialog", true);
            return "redirect:/accountant/settlements";
        }
    }

    @PostMapping({"/accountant/settlements/{id}/rebuild", "/accountant/settlements/{id}/recalculate"})
    public String rebuildDraft(@PathVariable Long id, RedirectAttributes flash) {
        try {
            service.rebuildLines(id);
            flash.addFlashAttribute("message", "Draft lines recalculated.");
        } catch (StatementDraftException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return String.format("redirect:/accountant/settlements/%s", id);
    }

    @PostMapping("/accountant/settlements/{id}/holds")
    public String holdOrder(@PathVariable Long id, @RequestParam Long orderId,
                            @RequestParam String reason, RedirectAttributes flash) {
        return applyDraftAction(id, flash, "Order placed on hold.", () -> service.hold(id, orderId, reason));
    }

    @PostMapping("/accountant/settlements/{id}/holds/{orderId}/release")
    public String releaseOrder(@PathVariable Long id, @PathVariable Long orderId, RedirectAttributes flash) {
        return applyDraftAction(id, flash, "Order released. Recalculate the draft to restore its lines.",
                () -> service.release(id, orderId));
    }

    @PostMapping("/accountant/settlements/{id}/adjustments")
    public String addAdjustment(@PathVariable Long id, @RequestParam java.math.BigDecimal amount,
                                @RequestParam String note, @RequestParam(required = false) Long compensationId,
                                RedirectAttributes flash) {
        try {
            service.addAdjustment(new AdjustmentCommand(id, amount, note, compensationId));
            flash.addFlashAttribute("message", "Adjustment added.");
        } catch (StatementDraftException ex) {
            flash.addFlashAttribute("adjustmentError", ex.getMessage());
        }
        return String.format("redirect:/accountant/settlements/%s?tab=adjustments", id);
    }

    @PostMapping("/accountant/settlements/{id}/cancel")
    public String cancelDraft(@PathVariable Long id, RedirectAttributes flash) {
        try {
            service.cancelDraft(id);
            flash.addFlashAttribute("message", "Draft cancelled.");
        } catch (StatementDraftException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/accountant/settlements";
    }

    @PostMapping("/accountant/settlements/{id}/close")
    public String closeStatement(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        try {
            var closed = closeService.close(id, principal.getName());
            flash.addFlashAttribute("message", closed.getStatus() == StatementStatus.PAID
                    ? "Statement closed with no transfer due. Negative balance carries forward."
                    : "Statement closed and ready for transfer.");
        } catch (StatementDraftException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return String.format("redirect:/accountant/settlements/%s", id);
    }

    @PostMapping("/accountant/settlements/{id}/transfer")
    public String recordTransfer(@PathVariable Long id,
                                 @RequestParam(required = false) String transferRef,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paidDate,
                                 Principal principal, RedirectAttributes flash) {
        try {
            closeService.recordTransfer(new TransferCommand(id, transferRef, paidDate), principal.getName());
            flash.addFlashAttribute("message", "Transfer recorded.");
        } catch (StatementDraftException ex) {
            flash.addFlashAttribute("transferError", ex.getMessage());
        }
        return String.format("redirect:/accountant/settlements/%s", id);
    }

    private String applyDraftAction(Long id, RedirectAttributes flash, String message, Runnable action) {
        try {
            action.run();
            flash.addFlashAttribute("message", message);
        } catch (StatementDraftException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return String.format("redirect:/accountant/settlements/%s", id);
    }

    @GetMapping("/accountant/settlements/{id}")
    public String detail(@PathVariable Long id, @RequestParam(required = false) String waybill,
                         @RequestParam(required = false) String type, @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "lines") String tab,
                         Model model) {
        var statement = statements.findDetailsById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        String query = waybill == null ? "" : waybill.trim();
        String activeTab = List.of("lines", "held", "adjustments").contains(tab) ? tab : "lines";
        if (statement.getStatus() != StatementStatus.DRAFT && !"lines".equals(activeTab)) {
            activeTab = "lines";
        }
        String lineType = "adjustments".equals(activeTab) ? StatementLineType.ADJUSTMENT.name()
                : type == null ? "" : type.trim();
        var result = lines.search(id, query, lineType, PageRequest.of(Math.max(0, page), 20));
        var rows = result.map(StatementLineRow::from);
        model.addAttribute("statement", StatementListRow.from(statement));
        model.addAttribute("entity", statement);
        model.addAttribute("activeTab", activeTab);
        model.addAttribute("heldOrders", statement.getStatus() == StatementStatus.DRAFT
                ? service.heldOrders(id) : List.of());
        model.addAttribute("availableCompensations", statement.getStatus() == StatementStatus.DRAFT
                ? service.availableCompensations(id) : List.of());
        model.addAttribute("lines", rows);
        model.addAttribute("waybill", query);
        model.addAttribute("type", lineType);
        model.addAttribute("lineTypes", Arrays.stream(StatementLineType.values()).toList());
        String statementPath = String.format("/accountant/settlements/%s", id);
        model.addAttribute("pagination", PaginationView.of(rows, "statement lines", statementPath,
                PaginationView.filters("waybill", query, "type", lineType, "tab", activeTab)));
        model.addAttribute("activeMenu", "acc-settlements");
        model.addAttribute("breadcrumbs", List.of(BreadcrumbItem.link("Sender reconciliation", "/accountant/settlements"),
                BreadcrumbItem.current(StatementListRow.no(id))));
        return "accountant/pages/statement-detail";
    }

    @GetMapping("/accountant/settlements/{id}/print")
    public String print(@PathVariable Long id, Model model) {
        var statement = statements.findDetailsById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        model.addAttribute("statement", StatementListRow.from(statement));
        model.addAttribute("entity", statement);
        model.addAttribute("bankAccountDisplay", statement.getBankAccount() == null ? "—"
                : String.format("%s · %s", statement.getBankAccount().getBankName(), statement.getBankAccount().getAccountNumber()));
        model.addAttribute("lines", lines.findByStatementIdOrderById(id).stream().map(StatementLineRow::from).toList());
        return "accountant/pages/statement-print";
    }
}
