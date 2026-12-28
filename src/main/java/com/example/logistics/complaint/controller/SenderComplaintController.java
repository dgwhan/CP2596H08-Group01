package com.example.logistics.complaint.controller;

import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.complaint.dto.ComplaintForm;
import com.example.logistics.complaint.repository.CompensationRepository;
import com.example.logistics.complaint.repository.ComplaintEvidenceRepository;
import com.example.logistics.complaint.repository.ComplaintRepository;
import com.example.logistics.complaint.service.ComplaintService;
import com.example.logistics.entities.Complaint;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.ComplaintType;
import com.example.logistics.order.service.ComplaintWindow;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;
import java.util.stream.Collectors;

/** SND-4, phía Sender. */
@Controller
@RequestMapping("/complaints")
@RequiredArgsConstructor
public class SenderComplaintController {
    private final ComplaintService service;
    private final ComplaintWindow window;
    private final ComplaintRepository complaints;
    private final ComplaintEvidenceRepository evidence;
    private final CompensationRepository compensations;
    private final ShipmentOrderRepository orders;
    private final SenderService senders;
    private final DocumentStore documents;

    @GetMapping
    public String list(Principal p, @RequestParam(defaultValue = "0") int page, Model model) {
        var mine = complaints.findByOrderCustomerIdOrderByIdDesc(customerId(p), PageRequest.of(Math.max(page, 0), 20));
        model.addAttribute("complaints", mine);
        model.addAttribute("compensations", compensations.findByComplaintIdIn(mine.map(Complaint::getId).getContent())
                .stream().collect(Collectors.toMap(c -> c.getComplaint().getId(), c -> c)));
        return "sender/pages/complaint-list";
    }

    @GetMapping("/new")
    public String form(Principal p, @RequestParam String order, Model model, RedirectAttributes ra) {
        ShipmentOrder o = ownOrder(p, order);
        String problem = window.problem(o);
        if (problem != null) {
            ra.addFlashAttribute("error", problem);
            return "redirect:/orders/" + o.getWaybillNo();
        }
        return form(new ComplaintForm(), o, model);
    }

    @PostMapping
    public String submit(Principal p, @RequestParam String order, @Valid @ModelAttribute("form") ComplaintForm form,
                         BindingResult errors, @RequestParam(required = false) List<MultipartFile> files,
                         Model model, RedirectAttributes ra) {
        ShipmentOrder o = ownOrder(p, order);
        if (errors.hasErrors()) {
            model.addAttribute("error", "The complaint was not sent. Check the highlighted fields and attach your files again.");
        } else {
            try {
                String no = service.submit(p.getName(), o.getWaybillNo(), form, files);
                ra.addFlashAttribute("ok", "Complaint " + no + " sent to KARGO.");
                return "redirect:/complaints/" + no;
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        return form(form, o, model);
    }

    @GetMapping("/{no}")
    public String detail(Principal p, @PathVariable String no, Model model) {
        model.addAttribute("view", service.view(own(p, no)));
        return "sender/pages/complaint-detail";
    }

    @GetMapping("/{no}/files/{id}")
    public ResponseEntity<Resource> file(Principal p, @PathVariable String no, @PathVariable Long id) {
        Long complaintId = own(p, no).getId();
        return evidence.findById(id).filter(e -> e.getComplaint().getId().equals(complaintId))
                .map(e -> documents.open(e.getFileUrl())).orElse(ResponseEntity.notFound().build());
    }

    private String form(ComplaintForm form, ShipmentOrder o, Model model) {
        model.addAttribute("form", form);
        model.addAttribute("order", o);
        model.addAttribute("types", ComplaintType.values());
        model.addAttribute("maxFiles", ComplaintService.MAX_FILES);
        return "sender/pages/complaint-form";
    }

    private Complaint own(Principal p, String no) {
        Long customerId = customerId(p);
        return complaints.findByComplaintNo(no).filter(c -> c.getOrder().getCustomer().getId().equals(customerId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private ShipmentOrder ownOrder(Principal p, String waybillNo) {
        return orders.findByWaybillNoAndCustomerId(waybillNo, customerId(p))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Long customerId(Principal p) {
        return senders.current(p.getName()).getId();
    }
}
