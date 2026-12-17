package com.example.logistics.entities.enums;

public enum ItemType {
    ORDER,
    TRIP,
    INCIDENT,
    BONUS,
    ALLOWANCE,
    PENALTY,
    PENALTY_FAIL,
    PENALTY_LATE,
    PENALTY_VIOLATION,
    WAIVED,
    COD_DEBT;

    public String getLabel() {
        return switch (this) {
            case PENALTY_FAIL -> "Failed delivery";
            case PENALTY_LATE -> "Late delivery";
            case PENALTY_VIOLATION -> "Violation";
            default -> name();
        };
    }
}
