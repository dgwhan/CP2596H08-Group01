package com.example.logistics.order.service;

import com.example.logistics.entities.Customer;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Kiểm tra quyền của Sender trên đơn trước khi ghi. */
@Component
@RequiredArgsConstructor
class SenderOrderAccess {
    private final ShipmentOrderRepository orders;
    private final SenderService senders;

    Customer activeSender(String email) {
        Customer sender = senders.current(email);
        if (!SenderService.canCreateOrder(sender)) {
            throw new IllegalStateException("Your account is suspended, so you cannot create or send orders.");
        }
        return sender;
    }

    // khóa dòng: Sender sửa hoặc hủy không chạy chồng lên lúc Dispatcher xác nhận
    ShipmentOrder own(Customer sender, String waybillNo) {
        return orders.lockByWaybillNo(waybillNo)
                .filter(x -> x.getCustomer().getId().equals(sender.getId()))
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
    }
}
