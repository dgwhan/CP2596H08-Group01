package com.example.logistics.order.controller;

import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.order.service.OrderLabelWriter;
import com.example.logistics.order.service.OrderReportService;
import com.example.logistics.sender.service.SenderDashboardService.Period;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.time.LocalDate;

/** File tải về của Sender: nhãn vận đơn PDF và báo cáo Excel theo kỳ. */
@Controller
@RequiredArgsConstructor
public class OrderDocumentController {
    private final SenderOrders senderOrders;
    private final OrderLabelWriter labels;
    private final OrderReportService reports;

    @GetMapping("/orders/{waybillNo}/label")
    public ResponseEntity<byte[]> label(Principal p, @PathVariable String waybillNo) {
        ShipmentOrder o = senderOrders.own(p, waybillNo);
        if (!o.getStatus().hasLabel()) throw new ResponseStatusException(HttpStatus.CONFLICT);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + o.getWaybillNo() + ".pdf\"")
                .body(labels.write(o, senderOrders.item(o)));
    }

    @GetMapping("/sender/export")
    public ResponseEntity<byte[]> export(Principal principal,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Period period;
        try {
            period = Period.of(from, to);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"kargo-orders-" + from + "-" + to + ".xlsx\"")
                .body(reports.export(principal.getName(), period));
    }
}
