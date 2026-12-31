package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.repository.PaymentProofRepository;
import com.example.logistics.accountant.service.PaymentProofService;
import com.example.logistics.accountant.service.ArPaymentService;
import com.example.logistics.accountant.dto.ConfirmPaymentProofRequest;
import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

/** ACC-3: Accountant đối chiếu chứng từ chuyển khoản Sender gửi. */
@Controller
@RequestMapping(PaymentProofController.PAGE)
@RequiredArgsConstructor
public class PaymentProofController {
    static final String PAGE = "/receivables/payment-proofs";
    private final PaymentProofService service;
    private final PaymentProofRepository proofs;
    private final DocumentStore documents;
    private final ArPaymentService payments;

    @GetMapping
    public String page(@RequestParam(defaultValue = "PENDING") String status,
                       @RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        RequestStatus selected = switch (status.toUpperCase(Locale.ROOT)) {
            case "APPROVED" -> RequestStatus.APPROVED;
            case "REJECTED" -> RequestStatus.REJECTED;
            default -> RequestStatus.PENDING;
        };
        String query = q.trim();
        model.addAttribute("results", proofs.search(selected, query.toLowerCase(Locale.ROOT),
                PageRequest.of(Math.max(0, page), 20)));
        model.addAttribute("selected", selected.name());
        model.addAttribute("pendingCount", proofs.countByStatus(RequestStatus.PENDING));
        model.addAttribute("q", query);
        return "accountant/pages/payment-proofs";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        var proof = proofs.findDetail(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("proof", proof);
        model.addAttribute("invoiceContext", payments.invoiceContext(proof.getInvoice().getId()));
        model.addAttribute("invoice", proof.getInvoice());
        return "accountant/pages/payment-proof-detail";
    }

    @PostMapping("/{id}/approve")
    public String approve(Principal p, @PathVariable Long id, @RequestParam BigDecimal amount,
                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate transactionDate,
                          @RequestParam String bankReference, @RequestParam Long version, RedirectAttributes ra) {
        return Forms.submit(ra, PAGE + "/" + id, () -> service.approve(p.getName(), id,
                new ConfirmPaymentProofRequest(amount, transactionDate, bankReference, version)));
    }

    @PostMapping("/{id}/reject")
    public String reject(Principal p, @PathVariable Long id, @RequestParam String reason, RedirectAttributes ra) {
        return Forms.submit(ra, PAGE + "/" + id, () -> service.reject(p.getName(), id, reason));
    }

    @GetMapping("/{id}/document")
    public ResponseEntity<Resource> document(@PathVariable Long id) {
        return proofs.findById(id).map(x -> documents.open(x.getDocumentUrl()))
                .orElse(ResponseEntity.notFound().build());
    }
}
