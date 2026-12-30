package com.example.logistics.accountant.dto;

import java.math.BigDecimal;
import java.util.List;

public record PayrollLineItemPage(
        String category,
        List<ItemRow> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public record ItemRow(
            Long id,
            String itemType,
            String code,
            String subCode,
            String primaryText,
            String secondaryText,
            String tertiaryText,
            String status,
            String policyDate,
            BigDecimal codAmount,
            BigDecimal amount
    ) {
    }
}

