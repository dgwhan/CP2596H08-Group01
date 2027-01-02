package com.example.logistics.trip.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.trip.service.IncidentService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDateTime;

@Controller
@RequestMapping("/incidents")
@RequiredArgsConstructor
public class IncidentController {
    private final IncidentService service;

    @GetMapping
    public String list(Principal p, @RequestParam(defaultValue = "") String status, Model model) {
        model.addAttribute("incidents", service.list(service.hubOf(p.getName()), status));
        model.addAttribute("status", status);
        options(model);
        return "incident/list";
    }

    @PostMapping
    public String create(Principal p, @RequestParam String code, @RequestParam String type,
                         @RequestParam String severity, @RequestParam String description, RedirectAttributes ra) {
        try {
            Long id = service.create(service.hubOf(p.getName()), p.getName(), code, type, severity, description);
            ra.addFlashAttribute("ok", "Incident created.");
            return "redirect:/incidents/" + id;
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/incidents";
        }
    }

    @GetMapping("/{id}")
    public String detail(Principal p, @PathVariable Long id, Model model) {
        Long hubId = service.hubOf(p.getName());
        try {
            model.addAttribute("i", service.find(hubId, id));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("staff", service.staff(hubId));
        options(model);
        model.addAttribute("history", service.history(id));
        model.addAttribute("actions", IncidentService.ACTIONS);
        model.addAttribute("faults", IncidentService.FAULTS);
        return "incident/detail";
    }

    @PostMapping("/{id}")
    public String update(Principal p, @PathVariable Long id, @RequestParam String type,
                         @RequestParam String severity, @RequestParam(required = false) Long assigneeId,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dueAt,
                         RedirectAttributes ra) {
        return Forms.submit(ra, "/incidents/" + id,
                () -> service.update(service.hubOf(p.getName()), p.getName(), id, type, severity, assigneeId, dueAt));
    }

    @PostMapping("/{id}/actions")
    public String propose(Principal p, @PathVariable Long id, @RequestParam String action,
                          @RequestParam String note, RedirectAttributes ra) {
        return Forms.submit(ra, "/incidents/" + id,
                () -> service.propose(service.hubOf(p.getName()), p.getName(), id, action, note));
    }

    @PostMapping("/{id}/close")
    public String close(Principal p, @PathVariable Long id, @RequestParam String rootCause,
                        @RequestParam String remedy, @RequestParam String faultKind,
                        @RequestParam(defaultValue = "false") boolean damage, RedirectAttributes ra) {
        return Forms.submit(ra, "/incidents/" + id,
                () -> service.close(service.hubOf(p.getName()), p.getName(), id, rootCause, remedy, faultKind, damage));
    }

    private void options(Model model) {
        model.addAttribute("types", IncidentService.TYPES);
        model.addAttribute("severities", IncidentService.SEVERITIES);
    }
}