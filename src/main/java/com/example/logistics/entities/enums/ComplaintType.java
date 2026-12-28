package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ComplaintType {
    DELAYED("Late delivery"),
    LOST("Lost"),
    DAMAGED("Damaged"),
    MISSING_ITEM("Wrong or missing items"),
    COD_MISMATCH("Wrong COD amount");

    private final String label;
}
