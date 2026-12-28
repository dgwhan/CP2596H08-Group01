package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.repository.PaymentProofRepository;
import com.example.logistics.accountant.service.PaymentProofService;
import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

/** ACC-3: Accountant đối chiếu chứng từ chuyển khoản Sender gửi. */
@Controller
@RequestMapping(PaymentProofController.PAGE)
@RequiredArgsConstructor
public class PaymentProofController {
    static final String PAGE = "/receivables/payment-proofs";
    private final PaymentProofService service;
    private final PaymentProofRepository proofs;
    private final DocumentStore documents;

    @GetMapping
    public String page(Model model) {
        model.addAttribute("pending", proofs.findByStatusOrderById(RequestStatus.PENDING));
        model.addAttribute("done", proofs.findTop20ByStatusNotOrderByUpdatedAtDesc(RequestStatus.PENDING));
        return "accountant/pages/payment-proofs";
    }

    @PostMapping("/{id}/approve")
    public String approve(Principal p, @PathVariable Long id, RedirectAttributes ra) {
        return Forms.submit(ra, PAGE, () -> service.approve(p.getName(), id));
    }

    @PostMapping("/{id}/reject")
    public String reject(Principal p, @PathVariable Long id, @RequestParam String reason, RedirectAttributes ra) {
        return Forms.submit(ra, PAGE, () -> service.reject(p.getName(), id, reason));
    }

    @GetMapping("/{id}/document")
    public ResponseEntity<Resource> document(@PathVariable Long id) {
        return proofs.findById(id).map(x -> documents.open(x.getDocumentUrl()))
                .orElse(ResponseEntity.notFound().build());
    }
}
