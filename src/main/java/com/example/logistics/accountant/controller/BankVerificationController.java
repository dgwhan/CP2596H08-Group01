package com.example.logistics.accountant.controller;

import com.example.logistics.common.util.Forms;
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

    @GetMapping
    public String page(Model model) {
        model.addAttribute("title", "Bank verification");
        model.addAttribute("menu", "acc-bank");
        model.addAttribute("base", PAGE);
        model.addAttribute("pending", reviews.waiting(ChangeRequestService.BANK));
        model.addAttribute("done", reviews.recentlyReviewed(ChangeRequestService.BANK));
        return "review/account-requests";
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
