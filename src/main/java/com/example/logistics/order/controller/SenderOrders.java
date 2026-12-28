package com.example.logistics.order.controller;

import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;

/** Đọc đơn cho các trang của Sender: luôn lọc theo chủ đơn, đơn của người khác coi như không có. */
@Component
@RequiredArgsConstructor
class SenderOrders {
    private final ShipmentOrderRepository orders;
    private final OrderItemRepository items;
    private final SenderService senders;

    Long customerId(Principal p) {
        return senders.current(p.getName()).getId();
    }

    ShipmentOrder own(Principal p, String waybillNo) {
        return orders.findByWaybillNoAndCustomerId(waybillNo, customerId(p))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    OrderItem item(ShipmentOrder o) {
        return items.findFirstByOrderIdOrderById(o.getId()).orElseThrow();
    }
}
