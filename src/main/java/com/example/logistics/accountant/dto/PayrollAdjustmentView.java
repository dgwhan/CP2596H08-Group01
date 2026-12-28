package com.example.logistics.accountant.dto;

import java.math.BigDecimal;

public record PayrollAdjustmentView(
        Long id,
        BigDecimal amount,
        String reason,
        Long sourcePeriodId,
        String sourcePeriodLabel,
        String createdByEmail
) {
}

