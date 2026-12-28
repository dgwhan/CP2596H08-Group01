package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.AdjustmentDirection;

import java.math.BigDecimal;

/** Captures an immediately approved invoice adjustment. */
public record AdjustDebtRequest(Long invoiceId, AdjustmentDirection direction, BigDecimal amount,
                                String reason, String documentUrl) {
}
