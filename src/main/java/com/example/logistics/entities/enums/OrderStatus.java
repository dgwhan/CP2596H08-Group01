package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum OrderStatus {
    DRAFT("Draft"),
    PENDING("Pending"),
    CONFIRMED("Confirmed"),
    PICKED_UP("Picked up"),
    IN_TRANSIT("In transit"),
    OUT_FOR_DELIVERY("Out for delivery"),
    DELIVERED("Delivered"),
    DELIVERY_FAILED("Delivery failed"),
    RETURNING("Returning"),
    RETURNED("Returned"),
    CANCELLED("Cancelled"),
    REJECTED("Rejected");

    private final String label;
}
