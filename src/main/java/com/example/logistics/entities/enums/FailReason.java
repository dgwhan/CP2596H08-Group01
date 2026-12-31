package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum FailReason {
    CUSTOMER_UNAVAILABLE("Recipient not available"),
    CUSTOMER_UNREACHABLE("Could not contact the recipient"),
    WRONG_ADDRESS("Wrong address"),
    CUSTOMER_REFUSED("Recipient refused the parcel"),
    DAMAGED("Parcel damaged"),
    OTHER("Other");

    private final String label;
}
