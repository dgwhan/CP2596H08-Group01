package com.example.logistics.order.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.order.service.OrderStatusService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

/** DSP-3, bước 1: Dispatcher tiếp nhận đơn Chờ xác nhận, ngày lấy gần nhất trước. */
@Controller
@RequestMapping("/dispatch/orders")
@RequiredArgsConstructor
public class OrderReceptionController {
    private static final String LIST = "/dispatch/orders";
    private final OrderStatusService service;
    private final ShipmentOrderRepository orders;

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("orders", orders.findByStatus(OrderStatus.PENDING,
                PageRequest.of(Math.max(page, 0), 20, Sort.by("pickupDate", "id"))));
        return "order/reception";
    }

    @PostMapping("/{waybillNo}/confirm")
    public String confirm(Principal p, @PathVariable String waybillNo, RedirectAttributes ra) {
        return Forms.submit(ra, LIST, () -> service.confirm(p.getName(), waybillNo));
    }

    @PostMapping("/{waybillNo}/reject")
    public String reject(Principal p, @PathVariable String waybillNo, @RequestParam String reason,
                         RedirectAttributes ra) {
        return Forms.submit(ra, LIST, () -> service.reject(p.getName(), waybillNo, reason));
    }
}
