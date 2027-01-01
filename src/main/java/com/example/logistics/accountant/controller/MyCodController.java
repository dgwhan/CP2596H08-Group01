package com.example.logistics.accountant.controller;

import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.entities.enums.CodStatus;
import com.example.logistics.accountant.service.MyCodService;
import com.example.logistics.fleet.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.time.LocalDate;

@Controller
@RequestMapping("/my/cod")
@RequiredArgsConstructor
public class MyCodController {
    private final MyCodService cod;
    private final DriverRepository staff;
    private final DocumentStore documents;

    @GetMapping
    public String list(Principal p, @RequestParam(defaultValue = "0") int page,
                       @RequestParam(required = false) Integer jump,
                       @RequestParam(defaultValue = "") String waybill,
                       @RequestParam(required = false) CodStatus status,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, Model model) {
        if (waybill.length() > 20 || (from != null && to != null && from.isAfter(to))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid COD filters.");
        }
        Long staffId = staffId(p);
        int requestedPage = jump == null ? Math.max(page, 0) : Math.max(jump - 1, 0);
        if (requestedPage > 100000000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page.");
        var rows = cod.list(staffId, from, to, status, waybill, PageRequest.of(requestedPage, 20));
        if (rows.getTotalPages() > 0 && requestedPage >= rows.getTotalPages()) {
            rows = cod.list(staffId, from, to, status, waybill, PageRequest.of(rows.getTotalPages() - 1, 20));
        }
        model.addAttribute("summary", cod.summary(staffId));
        model.addAttribute("rows", rows);
        filters(model, rows.getNumber(), waybill, status, from, to);
        model.addAttribute("statuses", CodStatus.values());
        return "trip/my-cod";
    }

    @GetMapping("/{id}")
    public String detail(Principal p, @PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "") String waybill, @RequestParam(required = false) CodStatus status,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, Model model) {
        Long staffId = staffId(p);
        model.addAttribute("row", cod.detail(staffId, id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("hasProof", cod.proof(staffId, id).filter(documents::isStoredName).isPresent());
        filters(model, page, waybill, status, from, to);
        return "trip/my-cod-detail";
    }

    @GetMapping("/{id}/photo")
    public ResponseEntity<Resource> photo(Principal p, @PathVariable Long id) {
        Long staffId = staffId(p);
        String name = cod.proof(staffId, id).filter(documents::isStoredName)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return documents.open(name);
    }

    private Long staffId(Principal p) {
        return staff.findByUserEmail(p.getName()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)).getId();
    }

    private static void filters(Model model, int page, String waybill, CodStatus status, LocalDate from, LocalDate to) {
        model.addAttribute("pageNumber", Math.max(page, 0));
        model.addAttribute("waybill", waybill.length() <= 20 ? waybill : "");
        model.addAttribute("selectedStatus", status);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
    }
}
