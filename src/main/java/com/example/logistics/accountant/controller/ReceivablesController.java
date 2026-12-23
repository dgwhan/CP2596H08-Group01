package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.ArReceivablesListView;
import com.example.logistics.accountant.service.ArInvoiceService;
import com.example.logistics.entities.enums.InvoiceStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
@RequestMapping("/receivables")
@RequiredArgsConstructor
public class ReceivablesController {
    private final ArInvoiceService invoiceService;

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
}
