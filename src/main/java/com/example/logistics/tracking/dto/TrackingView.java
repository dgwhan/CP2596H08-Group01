package com.example.logistics.tracking.dto;

import com.example.logistics.entities.enums.OrderStatus;

import java.time.LocalDateTime;
import java.util.List;

/** Thông tin vận đơn cho người nhận xem công khai: chỉ khu vực, số điện thoại đã che. */
public record TrackingView(
        String waybillCode,
        OrderStatus statusCode,
        String statusLabel,
        String originArea,
        String destinationArea,
        String receiverPhoneMasked,
        LocalDateTime updatedAt,
        List<Event> events) {

    public record Event(LocalDateTime time, String title, String place) {}
}
