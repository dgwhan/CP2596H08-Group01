package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.RecordPaymentRequest;
import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.service.ArPaymentService;
import com.example.logistics.accountant.service.ArDocumentService;
import com.example.logistics.common.ui.BreadcrumbItem;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** Handles the sender payment form and its submission. */
@Controller
@RequestMapping("/receivables/payments")
@RequiredArgsConstructor
public class ArPaymentController {
    private final ArPaymentService payments;
    private final ArDocumentService documents;

    /**
     * Displays the payment form for a sender.
     *
     * @param customerId optional sender ID
     * @param invoiceId optional selected invoice ID
     * @param model view model
     * @return payment form view
     */
    @GetMapping("/new")
    public String form(@RequestParam(required = false) Long customerId,
                       @RequestParam(required = false) Long invoiceId, Model model) {
        RecordPaymentRequest previous = (RecordPaymentRequest) model.getAttribute("paymentForm");
        Long selectedInvoice = previous == null ? invoiceId : previous.invoiceId();
        ArPaymentService.InvoicePaymentContext fixedContext = null;
        if (selectedInvoice != null) {
            try {
                fixedContext = payments.invoiceContext(selectedInvoice);
                model.addAttribute("fixedContext", fixedContext);
                customerId = fixedContext.sender().id();
                if (previous != null) {
                    model.addAttribute("paymentForm", new RecordPaymentRequest(
                            customerId, selectedInvoice, previous.amount(), previous.paidDate(),
                            previous.method(), previous.referenceNo(), previous.documentUrl()));
                }
            } catch (ArBillingException e) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
            }
        }
        if (!model.containsAttribute("paymentForm")) {
            LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
            model.addAttribute("paymentForm", new RecordPaymentRequest(
                    customerId, selectedInvoice, null, today, "BANK_TRANSFER", "", ""));
        }
        RecordPaymentRequest form = (RecordPaymentRequest) model.getAttribute("paymentForm");
        if (selectedInvoice == null) {
            model.addAttribute("senders", payments.senders());
            var invoices = payments.payableInvoices(form == null ? customerId : form.customerId());
            model.addAttribute("invoices", invoices);
            model.addAttribute("totalBalance", invoices.stream().map(ArPaymentService.InvoiceOption::balance)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        model.addAttribute("methods", ArPaymentService.METHODS);
        List<BreadcrumbItem> breadcrumbs = fixedContext != null
                ? List.of(
                        BreadcrumbItem.link("Receivables", "/receivables"),
                        BreadcrumbItem.link("Invoices", "/receivables/invoices"),
                        BreadcrumbItem.link(fixedContext.invoice().number(), "/receivables/invoices/" + selectedInvoice),
                        BreadcrumbItem.current("Record payment"))
                : List.of(
                        BreadcrumbItem.link("Receivables", "/receivables"),
                        BreadcrumbItem.link("Invoices", "/receivables/invoices"),
                        BreadcrumbItem.current("Record payment"));
        model.addAttribute("breadcrumbs", breadcrumbs);
        model.addAttribute("activeMenu", "acc-receivables-invoices");
        return "accountant/pages/receivables-payment";
    }

    /**
     * Records a payment or returns to the form with an error.
     *
     * @param request payment details
     * @param bindingResult form binding errors
     * @param principal signed-in accountant
     * @param flash redirect attributes
     * @return redirect to the invoice list or payment form
     */
    @PostMapping
    public String record(@ModelAttribute RecordPaymentRequest request, BindingResult bindingResult,
                         @RequestParam(required = false) MultipartFile file,
                         @RequestParam(required = false) String returnTo,
                         Principal principal, RedirectAttributes flash) {
        boolean returnToInvoice = "invoice".equals(returnTo) && request.invoiceId() != null;
        try {
            if (bindingResult.hasErrors()) {
                throw new ArBillingException("Enter a valid amount and payment date (dd/MM/yyyy).");
            }
            documents.withDocument(file, false, name -> payments.record(new RecordPaymentRequest(
                    request.customerId(), request.invoiceId(), request.amount(), request.paidDate(),
                    request.method(), request.referenceNo(), name), principal.getName()));
            flash.addFlashAttribute("message", "Payment recorded.");
            return returnToInvoice
                    ? "redirect:/receivables/invoices/" + request.invoiceId()
                    : "redirect:/receivables/invoices";
        } catch (ArBillingException e) {
            if (returnToInvoice) {
                flash.addFlashAttribute("paymentError", e.getMessage());
                flash.addFlashAttribute("paymentForm", request);
                return "redirect:/receivables/invoices/" + request.invoiceId();
            }
            flash.addFlashAttribute("error", e.getMessage());
            flash.addFlashAttribute("paymentForm", request);
            return "redirect:/receivables/payments/new";
        }
    }
}
