package com.example.logistics.accountant.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.accountant.service.BankVerificationService;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.Locale;
import com.example.logistics.sender.service.ChangeRequestService;
import com.example.logistics.sender.service.ChangeReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

/** Accountant xác minh tài khoản nhận COD của Sender (SND-1) trước khi có hiệu lực. */
@Controller
@RequestMapping(BankVerificationController.PAGE)
@RequiredArgsConstructor
public class BankVerificationController {
    static final String PAGE = "/bank-verifications";
    private final ChangeReviewService reviews;
    private final BankVerificationService verification;

    @GetMapping
    public String page(@RequestParam(defaultValue = "PENDING") String tab,
                       @RequestParam(defaultValue = "") String q, Model model) {
        ChangeRequestStatus status = switch (tab.toUpperCase(Locale.ROOT)) {
            case "APPROVED" -> ChangeRequestStatus.APPROVED;
            case "REJECTED" -> ChangeRequestStatus.REJECTED;
            default -> ChangeRequestStatus.PENDING;
        };
        model.addAttribute("rows", verification.list(status, q));
        model.addAttribute("selected", status.name());
        model.addAttribute("query", q);
        return "accountant/pages/bank-verifications";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("bankRequest", verification.detail(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "accountant/pages/bank-verification-detail";
    }

    @PostMapping("/{id}/approve")
    public String approve(Principal p, @PathVariable Long id, @RequestParam(required = false) String note,
                          RedirectAttributes ra) {
        return Forms.submit(ra, PAGE, () -> reviews.approve(p.getName(), ChangeRequestService.BANK, id, note));
    }

    @PostMapping("/{id}/reject")
    public String reject(Principal p, @PathVariable Long id, @RequestParam String note, RedirectAttributes ra) {
        return Forms.submit(ra, PAGE, () -> reviews.reject(p.getName(), ChangeRequestService.BANK, id, note));
    }

    @GetMapping("/{id}/document")
    public ResponseEntity<Resource> document(@PathVariable Long id) {
        return reviews.document(ChangeRequestService.BANK, id);
    }
}
