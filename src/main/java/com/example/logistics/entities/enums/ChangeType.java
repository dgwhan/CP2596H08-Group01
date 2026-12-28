package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ChangeType {
    ADDRESS("Address change"),
    RECIPIENT("Recipient or COD change"),
    PICKUP_DATE("Pickup date change"),
    CANCEL("Cancellation"),
    OTHER("Order change"),
    REDELIVER("Deliver again"),
    RETURN("Early return");

    private final String label;
}
