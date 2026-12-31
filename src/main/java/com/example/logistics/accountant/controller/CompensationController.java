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
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;

@Controller
@RequestMapping("/receivables/compensations")
@RequiredArgsConstructor
public class CompensationController {
    private final CompensationService service;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "PENDING") String tab, Model model) {
        boolean processed = "PROCESSED".equalsIgnoreCase(tab);
        model.addAttribute("rows", processed ? service.processed(q) : service.unbooked(q));
        model.addAttribute("processed", processed);
        model.addAttribute("query", q);
        return "accountant/pages/compensations";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        try {
            model.addAttribute("row", service.detail(id));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
        return "accountant/pages/compensation-detail";
    }

    @PostMapping("/{id}/book")
    public String book(Principal p, @PathVariable Long id, @RequestParam Long invoiceId, @RequestParam String reason,
                       RedirectAttributes ra) {
        return Forms.submit(ra, "/receivables/compensations", () -> service.book(p.getName(), id, invoiceId, reason));
    }
}
