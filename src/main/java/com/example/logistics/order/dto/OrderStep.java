package com.example.logistics.order.dto;

import com.example.logistics.entities.OrderStatusHistory;
import com.example.logistics.entities.enums.OrderStatus;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** Một bước trong hành trình đơn, giờ Việt Nam. */
public record OrderStep(LocalDateTime at, OrderStatus status, String note) {
    public static OrderStep of(OrderStatusHistory h) {
        return new OrderStep(LocalDateTime.ofInstant(h.getChangedAt(), ZoneId.of("Asia/Ho_Chi_Minh")),
                h.getToStatus(), h.getNote());
    }
}
