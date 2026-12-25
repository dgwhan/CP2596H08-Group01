package com.example.logistics.complaint.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.complaint.repository.ComplaintEvidenceRepository;
import com.example.logistics.complaint.repository.ComplaintRepository;
import com.example.logistics.complaint.service.ComplaintService;
import com.example.logistics.entities.Complaint;
import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.enums.ComplaintStatus;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.order.dto.OrderStep;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.sender.service.DocumentStore;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;

/** SND-4, phía Admin: giải quyết khiếu nại. */
@Controller
@RequestMapping("/admin/complaints")
@RequiredArgsConstructor
public class AdminComplaintController {
    private static final String LIST = "/admin/complaints/";

    private final ComplaintService service;
    private final ComplaintRepository complaints;
    private final ComplaintEvidenceRepository evidence;
    private final OrderItemRepository items;
    private final OrderFeeLineRepository fees;
    private final OrderStatusHistoryRepository orderHistory;
    private final DocumentStore documents;

    /** Khiếu nại mới xếp cũ nhất trước, đã giải quyết xếp mới nhất trước. */
    @GetMapping
    public String list(@RequestParam(defaultValue = "false") boolean resolved,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        var request = PageRequest.of(Math.max(page, 0), 20);
        model.addAttribute("complaints", resolved
                ? complaints.findByStatusNotOrderByIdDesc(ComplaintStatus.OPEN, request)
                : complaints.findByStatusOrderById(ComplaintStatus.OPEN, request));
        model.addAttribute("resolved", resolved);
        return "admin/pages/complaint-list";
    }

    @GetMapping("/{no}")
    public String detail(@PathVariable String no, Model model) {
        Complaint c = find(no);
        Long orderId = c.getOrder().getId();
        OrderItem item = items.findFirstByOrderIdOrderById(orderId).orElseThrow();
        model.addAttribute("view", service.view(c));
        model.addAttribute("order", c.getOrder());
        model.addAttribute("item", item);
        model.addAttribute("goodsLabel", GoodsType.valueOf(item.getItemType()).getLabel());
        model.addAttribute("fees", fees.findByOrderIdOrderById(orderId));
        model.addAttribute("steps", orderHistory.findByOrderIdOrderByIdDesc(orderId).stream().map(OrderStep::of).toList());
        return "admin/pages/complaint-detail";
    }

    @PostMapping("/{no}/accept")
    public String accept(Principal p, @PathVariable String no, @RequestParam(required = false) BigDecimal amount,
                         RedirectAttributes ra) {
        return Forms.submit(ra, LIST + find(no).getComplaintNo(), () -> service.accept(p.getName(), no, amount));
    }

    @PostMapping("/{no}/reject")
    public String reject(Principal p, @PathVariable String no, @RequestParam String reason, RedirectAttributes ra) {
        return Forms.submit(ra, LIST + find(no).getComplaintNo(), () -> service.reject(p.getName(), no, reason));
    }

    @GetMapping("/{no}/files/{id}")
    public ResponseEntity<Resource> file(@PathVariable String no, @PathVariable Long id) {
        Long complaintId = find(no).getId();
        return evidence.findById(id).filter(e -> e.getComplaint().getId().equals(complaintId))
                .map(e -> documents.open(e.getFileUrl())).orElse(ResponseEntity.notFound().build());
    }

    private Complaint find(String no) {
        return complaints.findByComplaintNo(no).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
