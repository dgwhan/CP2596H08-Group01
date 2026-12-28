package com.example.logistics.accountant.dto;

import java.math.BigDecimal;

public record ArReceivablesSummary(
        BigDecimal totalOutstanding,
        BigDecimal overdueAmount,
        long overdueCount,
        long dueSoonCount,
        long unbilledOrderCount,
        BigDecimal unbilledAmount
) {
}

