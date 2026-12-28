package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.CodStage;
import com.example.logistics.accountant.dto.TransactionKind;
import com.example.logistics.accountant.repository.SenderCodRepository;
import com.example.logistics.common.excel.ExcelSheets;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.StatementStatus;
import com.example.logistics.sender.service.ChangeRequestService;
import com.example.logistics.sender.service.SenderDashboardService.Period;
import com.example.logistics.sender.service.SenderService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** ACC-4, phía Sender: số dư COD, lịch sử giao dịch, bảng kê đối soát. Chỉ đọc. */
@Controller
@RequestMapping("/sender/cod")
@RequiredArgsConstructor
public class SenderCodController {
    private final SenderCodRepository cod;
    private final SenderService senders;
    private final ChangeRequestService changeRequests;

    public record Total(long orders, BigDecimal amount) {}

    /** Kỳ không hợp lệ thì báo lỗi và quay về 30 ngày gần nhất. */
    @GetMapping
    public String page(Principal p, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(required = false) TransactionKind kind, @RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "0") int page, HttpServletRequest request, Model model) {
        Period period;
        try {
            period = Period.of(from, to);
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            period = Period.of(null, null);
        }
        Customer sender = senders.current(p.getName());
        Map<CodStage, Total> stages = new EnumMap<>(CodStage.class);
        for (CodStage s : CodStage.values()) stages.put(s, new Total(0, BigDecimal.ZERO));
        cod.totals(sender.getId()).forEach(t -> stages.put(t.getStage(), new Total(t.getOrders(), t.getAmount())));
        Map<TransactionKind, BigDecimal> kindTotals = new EnumMap<>(TransactionKind.class);
        cod.transactionTotals(sender.getId(), period.from(), period.to()).forEach(t -> kindTotals.put(t.getKind(), t.getAmount()));

        model.addAttribute("balance", cod.balance(sender.getId(), List.of(StatementStatus.SENT, StatementStatus.CLOSED)));
        model.addAttribute("stages", stages);
        model.addAttribute("notSettled", List.of(CodStage.WITH_COURIER, CodStage.RECEIVED, CodStage.ON_HOLD));
        model.addAttribute("bank", sender.getBankAccount());
        model.addAttribute("contract", sender.getContract());
        model.addAttribute("payoutOnHold", changeRequests.isPayoutOnHold(sender.getId()));
        model.addAttribute("period", period);
        model.addAttribute("kinds", TransactionKind.values());
        model.addAttribute("kindTotals", kindTotals);
        model.addAttribute("kind", kind);
        model.addAttribute("q", q.trim());
        model.addAttribute("transactions", cod.transactions(sender.getId(), period.from(), period.to(), name(kind), q.trim(),
                PageRequest.of(Math.max(page, 0), 20)));
        model.addAttribute("pageBase", pageBase("/sender/cod", request));
        model.addAttribute("statements", cod.findByCustomerIdAndStatusNotOrderByPeriodToDescIdDesc(
                sender.getId(), StatementStatus.DRAFT));
        return "sender/pages/cod";
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(Principal p, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                         @RequestParam(required = false) TransactionKind kind, @RequestParam(defaultValue = "") String q) {
        var rows = cod.transactions(senders.current(p.getName()).getId(), from, to, name(kind), q.trim(), Pageable.unpaged());
        return excel("kargo-transactions-" + from + "-" + to, new ExcelSheets().table("Transactions",
                List.of("Date", "Transaction", "Waybill", "Statement", "Transfer reference", "Status", "Amount (VND)"),
                rows.stream().map(t -> new Object[]{t.getOccurredOn(), t.getLabel(), t.getWaybillNo(), t.getStatementId().toString(),
                        t.getTransferRef(), t.getStatus().getLabel(), t.getAmount()}).toList()));
    }

    @GetMapping("/statements/{id}")
    public String statement(Principal p, @PathVariable Long id, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("s", cod.findByIdAndCustomerIdAndStatusNot(
                        id, senders.current(p.getName()).getId(), StatementStatus.DRAFT)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("lines", cod.lines(id, PageRequest.of(Math.max(page, 0), 50)));
        return "sender/pages/cod-statement";
    }

    /** Đường dẫn giữ nguyên bộ lọc cho nút chuyển trang; page và status do pager tự thêm. */
    static String pageBase(String path, HttpServletRequest request) {
        return UriComponentsBuilder.fromPath(path).query(request.getQueryString())
                .replaceQueryParam("page").replaceQueryParam("status").build().toUriString();
    }

    static ResponseEntity<byte[]> excel(String name, ExcelSheets sheets) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(ExcelSheets.CONTENT_TYPE))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + ".xlsx\"").body(sheets.toBytes());
    }

    private static String name(TransactionKind kind) {
        return kind == null ? "" : kind.name();
    }
}
