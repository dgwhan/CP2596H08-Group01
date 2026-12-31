package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.LocalTime;

/** Khung giờ Sender muốn KARGO đến lấy hàng. */
@Getter
@RequiredArgsConstructor
public enum PickupSlot {
    MORNING("Morning, 08:00 - 12:00", LocalTime.of(12, 0)),
    AFTERNOON("Afternoon, 13:00 - 17:00", LocalTime.of(17, 0)),
    EVENING("Evening, 17:00 - 20:00", LocalTime.of(20, 0));

    private final String label;
    private final LocalTime end;
}
