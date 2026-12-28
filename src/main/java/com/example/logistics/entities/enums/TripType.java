package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TripType {
    PICKUP("Pickup"),
    LINEHAUL("Linehaul"),
    DELIVERY("Delivery");

    private final String label;
}
