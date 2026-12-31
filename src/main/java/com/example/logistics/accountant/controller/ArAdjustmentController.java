package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.AdjustDebtRequest;
import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.service.ArAdjustmentService;
import com.example.logistics.accountant.service.ArDocumentService;
import com.example.logistics.accountant.service.ArPaymentService;
import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.entities.enums.AdjustmentDirection;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;

/** Handles adjustments for a selected invoice. */
@Controller
@RequestMapping("/receivables/invoices/{id}/adjustments")
@RequiredArgsConstructor
public class ArAdjustmentController {
    private final ArAdjustmentService adjustments;
    private final ArPaymentService payments;
    private final ArDocumentService documents;

    /** Displays the adjustment form for an invoice. */
    @GetMapping("/new")
    public String form(@PathVariable Long id, Model model) {
        ArPaymentService.InvoicePaymentContext context;
        try {
            context = payments.invoiceContext(id);
            model.addAttribute("context", context);
        } catch (ArBillingException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        }
        model.addAttribute("directions", AdjustmentDirection.values());
        if (!model.containsAttribute("adjustmentForm")) {
            model.addAttribute("adjustmentForm", new AdjustDebtRequest(id, AdjustmentDirection.INCREASE, null, "", ""));
        }
        model.addAttribute("invoiceId", id);
        model.addAttribute("activeMenu", "acc-receivables-invoices");
        model.addAttribute("breadcrumbs", List.of(BreadcrumbItem.link("Receivables", "/receivables"),
                BreadcrumbItem.link("Invoices", "/receivables/invoices"),
                BreadcrumbItem.link(context.invoice().number(), "/receivables/invoices/" + id),
                BreadcrumbItem.current("Adjust debt")));
        return "accountant/pages/receivables-adjustment";
    }

    /** Applies an adjustment and returns to the invoice. */
    @PostMapping
    public String apply(@PathVariable Long id, @ModelAttribute AdjustDebtRequest form, BindingResult binding,
                        @RequestParam(required = false) MultipartFile file,
                        @RequestParam(required = false) String returnTo,
                        Principal principal, RedirectAttributes flash) {
        boolean returnToInvoice = "invoice".equals(returnTo);
        try {
            if (binding.hasErrors()) {
                throw new ArBillingException("Enter a valid adjustment amount and direction.");
            }
            documents.withDocument(file, true, name -> adjustments.apply(
                    new AdjustDebtRequest(id, form.direction(), form.amount(), form.reason(), name), principal.getName()));
            flash.addFlashAttribute("message", "Adjustment approved.");
            return "redirect:/receivables/invoices/" + id;
        } catch (ArBillingException e) {
            flash.addFlashAttribute("adjustmentForm",
                    new AdjustDebtRequest(id, form.direction(), form.amount(), form.reason(), null));
            if (returnToInvoice) {
                flash.addFlashAttribute("adjustmentError", e.getMessage());
                return "redirect:/receivables/invoices/" + id;
            }
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/receivables/invoices/" + id + "/adjustments/new";
        }
    }
}
