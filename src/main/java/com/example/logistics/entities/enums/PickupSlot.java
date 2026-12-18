package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Khung giờ Sender muốn KARGO đến lấy hàng. */
@Getter
@RequiredArgsConstructor
public enum PickupSlot {
    MORNING("Morning, 08:00 - 12:00"),
    AFTERNOON("Afternoon, 13:00 - 17:00"),
    EVENING("Evening, 17:00 - 20:00");

    private final String label;
}
