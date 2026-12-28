package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.repository.PaymentProofRepository;
import com.example.logistics.accountant.service.ArDocumentService;
import com.example.logistics.accountant.service.ArInvoiceDetailService;
import com.example.logistics.accountant.service.PaymentProofService;
import com.example.logistics.accountant.service.SenderBillingService;
import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.sender.service.SenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.util.stream.Collectors;

/** ACC-3, phía Sender: hóa đơn, phiếu điều chỉnh, hạn mức và chứng từ thanh toán của chính mình. */
@Controller
@RequestMapping("/sender/invoices")
@RequiredArgsConstructor
public class SenderInvoiceController {
    private final SenderBillingService billing;
    private final ArInvoiceDetailService details;
    private final PaymentProofService proofService;
    private final PaymentProofRepository proofs;
    private final ArDocumentService uploads;
    private final DocumentStore documents;
    private final SenderService senders;

    @GetMapping
    public String list(Principal p, Model model) {
        model.addAttribute("o", billing.overview(p.getName()));
        model.addAttribute("checking", proofs.findByInvoiceCustomerIdAndStatus(
                senders.current(p.getName()).getId(), RequestStatus.PENDING).stream()
                .map(x -> x.getInvoice().getId()).collect(Collectors.toSet()));
        return "sender/pages/invoice-list";
    }

    @GetMapping("/{id}")
    public String detail(Principal p, @PathVariable Long id, @RequestParam(defaultValue = "0") int page, Model model) {
        requireOwn(p, id);
        var history = proofs.findByInvoiceIdOrderByIdDesc(id);
        model.addAttribute("id", id);
        model.addAttribute("d", details.find(id).orElseThrow());
        model.addAttribute("lines", details.orderLines(id, "", PageRequest.of(Math.max(page, 0), 20)));
        model.addAttribute("proofs", history);
        model.addAttribute("checking", history.stream().anyMatch(x -> x.getStatus() == RequestStatus.PENDING));
        model.addAttribute("today", LocalDate.now());
        return "sender/pages/invoice-detail";
    }

    @PostMapping("/{id}/proofs")
    public String submit(Principal p, @PathVariable Long id, @RequestParam BigDecimal amount,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paidOn,
                         @RequestParam String referenceNo, @RequestParam MultipartFile file, RedirectAttributes ra) {
        requireOwn(p, id);
        return Forms.submit(ra, "/sender/invoices/" + id, () -> uploads.withDocument(file, true, name -> {
            proofService.submit(p.getName(), id, amount, paidOn, referenceNo, name);
            return null;
        }));
    }

    @GetMapping("/{id}/proofs/{proofId}/document")
    public ResponseEntity<Resource> document(Principal p, @PathVariable Long id, @PathVariable Long proofId) {
        requireOwn(p, id);
        return proofs.findById(proofId).filter(x -> x.getInvoice().getId().equals(id))
                .map(x -> documents.open(x.getDocumentUrl())).orElse(ResponseEntity.notFound().build());
    }

    private void requireOwn(Principal p, Long id) {
        if (billing.ownInvoice(p.getName(), id).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
