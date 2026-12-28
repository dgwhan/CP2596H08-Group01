package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum StatementStatus {
    DRAFT("Draft"),
    SENT("Ready to check"),
    CLOSED("Awaiting transfer"),
    PAID("Paid to you");

    private final String label;
}
