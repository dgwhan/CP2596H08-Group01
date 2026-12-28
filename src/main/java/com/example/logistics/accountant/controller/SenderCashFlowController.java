package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.CashFlowFilter;
import com.example.logistics.accountant.dto.CodStage;
import com.example.logistics.accountant.repository.SenderCodRepository;
import com.example.logistics.common.excel.ExcelSheets;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.sender.service.SenderService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

/** Báo cáo dòng tiền của Sender: mỗi đơn thu bao nhiêu COD, tốn bao nhiêu cước, tiền đang ở đâu. */
@Controller
@RequestMapping("/sender/cash-flow")
@RequiredArgsConstructor
public class SenderCashFlowController {
    private static final List<OrderStatus> STATUSES = List.of(OrderStatus.CONFIRMED, OrderStatus.PICKED_UP, OrderStatus.IN_TRANSIT,
            OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED, OrderStatus.DELIVERY_FAILED, OrderStatus.RETURNING, OrderStatus.RETURNED);
    private final SenderCodRepository cod;
    private final SenderService senders;

    @GetMapping
    public String page(Principal p, @ModelAttribute("f") CashFlowFilter f, @RequestParam(defaultValue = "0") int page,
                       HttpServletRequest request, Model model) {
        Long customer = senders.current(p.getName()).getId();
        model.addAttribute("total", cod.cashFlowTotal(customer, f.bound()));
        model.addAttribute("rows", cod.cashFlow(customer, f.bound(), PageRequest.of(Math.max(page, 0), 20)));
        model.addAttribute("pageBase", SenderCodController.pageBase("/sender/cash-flow", request));
        model.addAttribute("services", ServiceType.values());
        model.addAttribute("statuses", STATUSES);
        model.addAttribute("stages", CodStage.values());
        return "sender/pages/cash-flow";
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(Principal p, @ModelAttribute("f") CashFlowFilter f) {
        var rows = cod.cashFlow(senders.current(p.getName()).getId(), f.bound(), Pageable.unpaged());
        return SenderCodController.excel("kargo-cash-flow-" + LocalDate.now(), new ExcelSheets().table("Cash flow",
                List.of("Waybill", "Recipient", "Service", "Order status", "Pickup date", "Finished on", "COD on order (VND)",
                        "COD collected (VND)", "Base fee (VND)", "Surcharge (VND)", "Discount (VND)", "Total fee (VND)",
                        "Fee paid by", "COD minus your fee (VND)", "Where the COD is", "Statement", "Invoice"),
                rows.stream().map(r -> new Object[]{r.getWaybillNo(), r.getRecipient(), r.getService().name(), r.getStatus().getLabel(),
                        r.getPickupDate(), r.getDoneOn(), r.getCodAmount(), r.getCollected(), r.getBaseFee(), r.getSurcharge(),
                        r.getDiscount(), r.getFee(), r.getReceiverPays() ? "Recipient" : "You", r.getNet(),
                        r.getStage() == null ? null : r.getStage().getLabel(),
                        r.getStatementId() == null ? null : r.getStatementId().toString(), r.getInvoiceNo()}).toList()));
    }
}
