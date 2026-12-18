package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum VehicleStatus {
    AVAILABLE("Available"),
    IN_USE("On a trip"),
    MAINTENANCE("Maintenance"),
    RETIRED("Retired");

    private final String label;
}