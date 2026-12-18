package com.example.logistics.accountant.dto;

public enum PolicyEffectivity {
    CURRENT("Currently effective"),
    UPCOMING("Upcoming"),
    EXPIRED("Expired");

    private final String label;

    PolicyEffectivity(String label) { this.label = label; }
    public String getLabel() { return label; }
}
