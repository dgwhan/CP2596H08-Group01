package com.example.logistics.order.controller;

import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.order.dto.OrderStep;
import com.example.logistics.order.repository.OrderChangeRequestRepository;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.order.service.ComplaintWindow;
import com.example.logistics.order.service.OrderChangeService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;

/** Tra cứu đơn của Sender: danh sách, tìm mã vận đơn, chi tiết và hành trình. */
@Controller
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderQueryController {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final SenderOrders senderOrders;
    private final ShipmentOrderRepository orders;
    private final OrderFeeLineRepository fees;
    private final OrderStatusHistoryRepository history;
    private final OrderChangeRequestRepository changes;
    private final OrderChangeService changeService;
    private final ComplaintWindow complaintWindow;

    public record ChangeLog(LocalDateTime at, String reason, Map<String, Object> detail, BigDecimal feeDiff) {}

    @GetMapping
    public String list(Principal p, @RequestParam(required = false) OrderStatus status,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        Long customerId = senderOrders.customerId(p);
        var request = PageRequest.of(Math.max(page, 0), 20, Sort.by("id").descending());
        model.addAttribute("orders", status == null ? orders.findByCustomerId(customerId, request)
                : orders.findByCustomerIdAndStatus(customerId, status, request));
        model.addAttribute("status", status);
        model.addAttribute("statuses", OrderStatus.values());
        return "sender/pages/order-list";
    }

    /** Ô tìm mã vận đơn trên header. */
    @GetMapping("/search")
    public String search(Principal p, @RequestParam(defaultValue = "") String code, RedirectAttributes ra) {
        var found = orders.findByWaybillNoAndCustomerId(code.trim().toUpperCase(Locale.ROOT), senderOrders.customerId(p));
        if (found.isPresent()) return "redirect:/orders/" + found.get().getWaybillNo();
        ra.addFlashAttribute("error", "You have no order with this waybill number.");
        return "redirect:/orders";
    }

    @GetMapping("/{waybillNo}")
    public String detail(Principal p, @PathVariable String waybillNo, Model model) {
        ShipmentOrder o = senderOrders.own(p, waybillNo);
        OrderItem item = senderOrders.item(o);
        model.addAttribute("order", o);
        model.addAttribute("item", item);
        model.addAttribute("goodsLabel", GoodsType.valueOf(item.getItemType()).getLabel());
        model.addAttribute("fees", fees.findByOrderIdOrderById(o.getId()));
        model.addAttribute("steps", history.findByOrderIdOrderByIdDesc(o.getId()).stream()
                .map(OrderStep::of).toList());
        model.addAttribute("changes", changes.findByOrderIdAndStatusOrderByIdDesc(o.getId(), RequestStatus.APPROVED)
                .stream().map(c -> new ChangeLog(LocalDateTime.ofInstant(c.getCreatedAt(), VN), c.getReason(),
                        c.getChangeDetail(), c.getFeeDiff()))
                .toList());
        model.addAttribute("editable", o.getStatus().isEditable());
        model.addAttribute("changeable", changeService.isChangeable(o));
        model.addAttribute("complainable", complaintWindow.problem(o) == null);
        model.addAttribute("printable", o.getStatus().hasLabel());
        return "sender/pages/order-detail";
    }
}
