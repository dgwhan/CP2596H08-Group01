package com.example.logistics.order.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.order.repository.OrderChangeRequestRepository;
import com.example.logistics.order.service.DeliveryRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

/** Dispatcher duyệt yêu cầu của Sender với đơn KARGO đang giữ (SND-3, EXE-4). */
@Controller
@RequestMapping(OrderRequestReviewController.PAGE)
@RequiredArgsConstructor
public class OrderRequestReviewController {
    static final String PAGE = "/dispatch/order-requests";
    private final DeliveryRequestService service;
    private final OrderChangeRequestRepository requests;

    @GetMapping
    public String page(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("pending", requests.findByStatusOrderById(RequestStatus.PENDING, PageRequest.of(Math.max(page, 0), 20)));
        model.addAttribute("done", requests.findTop20ByDecidedByNotNullOrderByDecidedAtDesc());
        return "order/requests";
    }

    @PostMapping("/{id}/approve")
    public String approve(Principal p, @PathVariable Long id, @RequestParam(required = false) String note, RedirectAttributes ra) {
        return Forms.submit(ra, PAGE, () -> service.approve(p.getName(), id, note));
    }

    @PostMapping("/{id}/reject")
    public String reject(Principal p, @PathVariable Long id, @RequestParam String reason, RedirectAttributes ra) {
        return Forms.submit(ra, PAGE, () -> service.reject(p.getName(), id, reason));
    }
}
