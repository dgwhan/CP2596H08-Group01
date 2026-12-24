package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.ArReceivablesListView;
import com.example.logistics.accountant.service.ArBillingService;
import com.example.logistics.accountant.service.ArInvoiceService;
import com.example.logistics.accountant.service.ArInvoiceDetailService;
import com.example.logistics.entities.enums.InvoiceStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;

@Controller
@RequestMapping("/receivables")
@RequiredArgsConstructor
public class ReceivablesController {
    private final ArInvoiceService invoiceService;
    private final ArBillingService billingService;
    private final ArInvoiceDetailService invoiceDetails;

    @GetMapping
    public String root() {
        return "redirect:/receivables/invoices";
    }

    @GetMapping("/invoices")
    public String invoices(@RequestParam(required = false) String q,
                           @RequestParam(required = false) InvoiceStatus status,
                           @RequestParam(defaultValue = "ALL") String due,
                           Model model) {
        ArReceivablesListView view = invoiceService.listView(q, status, due);
        model.addAttribute("summary", view.summary());
        model.addAttribute("invoices", view.invoices());
        model.addAttribute("hasAnyInvoices", view.hasAnyInvoices());
        model.addAttribute("invoiceStatuses", List.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.PAID));
        model.addAttribute("query", q == null ? "" : q);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedDue", due == null ? "ALL" : due.trim().toUpperCase());
        model.addAttribute("activeMenu", "acc-receivables-invoices");
        return "accountant/pages/receivables-invoices";
    }

    @GetMapping("/unbilled")
    public String unbilled(Model model) {
        ArReceivablesListView view = invoiceService.listView(null, null, "ALL");
        model.addAttribute("summary", view.summary());
        model.addAttribute("unbilledSenders", view.unbilledSenders());
        model.addAttribute("activeMenu", "acc-receivables-unbilled");
        return "accountant/pages/receivables-unbilled";
    }

    @GetMapping("/invoices/preview")
    public String preview(@RequestParam Long customerId, @RequestParam Long contractId,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ref,
                          @RequestParam(required = false) String periodDate,
                          Model model, RedirectAttributes flash) {
        if (periodDate != null) {
            try {
                ref = LocalDate.parse(periodDate, DateTimeFormatter.ofPattern("dd/MM/uuuu")
                        .withResolverStyle(ResolverStyle.STRICT));
            } catch (DateTimeParseException e) {
                model.addAttribute("dateError", "Enter a valid date in dd/MM/yyyy format.");
                model.addAttribute("dateInput", periodDate);
            }
        }
        try {
            model.addAttribute("preview", billingService.preview(customerId, contractId, ref));
        } catch (IllegalStateException e) {
            flash.addFlashAttribute("message", e.getMessage());
            return "redirect:/receivables/unbilled";
        }
        model.addAttribute("activeMenu", "acc-receivables-unbilled");
        return "accountant/pages/receivables-preview";
    }

    @GetMapping("/invoices/{id}")
    public String invoiceDetail(@PathVariable Long id, Model model) {
        model.addAttribute("detail", invoiceDetails.find(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invoice not found.")));
        model.addAttribute("activeMenu", "acc-receivables-invoices");
        return "accountant/pages/receivables-invoice-detail";
    }

    @GetMapping("/orders/{orderId}")
    public String orderDetail(@PathVariable Long orderId, @RequestParam Long customerId,
                              @RequestParam Long contractId,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ref,
                              Model model) {
        try {
            model.addAttribute("order", billingService.orderDetail(orderId, customerId, contractId));
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        }
        model.addAttribute("customerId", customerId);
        model.addAttribute("contractId", contractId);
        model.addAttribute("ref", ref);
        model.addAttribute("activeMenu", "acc-receivables-unbilled");
        return "accountant/pages/receivables-order-detail";
    }

    @PostMapping("/invoices")
    public String issue(@RequestParam Long customerId, @RequestParam Long contractId,
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ref,
                        @RequestParam BigDecimal expectedTotal,
                        Principal principal, RedirectAttributes flash) {
        try {
            String no = billingService.issue(customerId, contractId, ref, expectedTotal, principal.getName());
            flash.addFlashAttribute("message", "Invoice " + no + " issued.");
            return "redirect:/receivables/invoices";
        } catch (IllegalStateException e) {
            flash.addFlashAttribute("message", e.getMessage());
            return "redirect:/receivables/unbilled";
        }
    }
}
