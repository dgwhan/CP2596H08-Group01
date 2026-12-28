package com.example.logistics.sender.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.ChangeRequest;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.service.ChangeRequestService;
import com.example.logistics.sender.service.DocumentStore;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.Map;

/**
 * Admin duyệt yêu cầu của SND-1: pháp lý, nâng cấp BUSINESS.
 */
@Controller
@RequiredArgsConstructor
public class ChangeReviewController {
    private static final String ADMIN = "/admin/account-requests";

    private final ChangeRequestService service;
    private final ChangeRequestRepository requests;
    private final DocumentStore documents;

    public record Row(ChangeRequest request, Map<String, String> old, Map<String, String> fields) {}

    @GetMapping(ADMIN)
    public String adminPage(Model model) {
        return page(model, ChangeRequestService.CUSTOMER, ADMIN, "Account requests", "adm-account-requests");
    }

    @PostMapping(ADMIN + "/{id}/approve")
    public String adminApprove(Principal p, @PathVariable Long id, @RequestParam(required = false) String note,
                               RedirectAttributes ra) {
        return Forms.submit(ra, ADMIN, () -> service.approve(p.getName(), id, note));
    }

    @PostMapping(ADMIN + "/{id}/reject")
    public String adminReject(Principal p, @PathVariable Long id, @RequestParam String note, RedirectAttributes ra) {
        return Forms.submit(ra, ADMIN, () -> service.reject(p.getName(), id, note));
    }

    @GetMapping(ADMIN + "/{id}/document")
    public ResponseEntity<Resource> adminDocument(@PathVariable Long id) {
        return document(ChangeRequestService.CUSTOMER, id);
    }

    private String page(Model model, String type, String base, String title, String menu) {
        model.addAttribute("title", title);
        model.addAttribute("menu", menu);
        model.addAttribute("base", base);
        model.addAttribute("pending", requests.findByEntityTypeAndStatusOrderById(type, ChangeRequestStatus.PENDING)
                .stream().map(this::row).toList());
        model.addAttribute("done", requests.findTop20ByEntityTypeAndStatusNotOrderByReviewedAtDesc(
                type, ChangeRequestStatus.PENDING).stream().map(this::row).toList());
        return "review/account-requests";
    }

    private Row row(ChangeRequest r) {
        return new Row(r, service.old(r), service.read(r).fields());
    }

    // Admin chỉ mở được giấy tờ của loại yêu cầu mình được duyệt
    private ResponseEntity<Resource> document(String type, Long id) {
        String file = requests.findById(id).filter(r -> r.getEntityType().equals(type))
                .map(r -> service.read(r).file()).orElse(null);
        return file == null ? ResponseEntity.notFound().build() : documents.open(file);
    }
}
