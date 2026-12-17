package com.example.logistics.entities.enums;

public enum StaffType {
    DRIVER("Driver · pickup staff"),
    SHIPPER("Shipper · delivery staff"),
    HUB_OPERATOR("Hub operator"),
    OTHER("Other");

    private final String label;

    StaffType(String label) { this.label = label; }

    public String getLabel() { return label; }
}
