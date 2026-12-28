package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.service.CompensationService;
import com.example.logistics.common.util.Forms;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

@Controller
@RequestMapping("/receivables/compensations")
@RequiredArgsConstructor
public class CompensationController {
    private final CompensationService service;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("rows", service.unbooked());
        return "accountant/pages/compensations";
    }

    @PostMapping("/{id}/book")
    public String book(Principal p, @PathVariable Long id, @RequestParam Long invoiceId, @RequestParam String reason,
                       RedirectAttributes ra) {
        return Forms.submit(ra, "/receivables/compensations", () -> service.book(p.getName(), id, invoiceId, reason));
    }
}
