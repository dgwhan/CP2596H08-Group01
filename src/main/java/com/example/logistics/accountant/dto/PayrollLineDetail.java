package com.example.logistics.accountant.dto;

import com.example.logistics.entities.PayrollLine;

import java.math.BigDecimal;
import java.util.List;

public record PayrollLineDetail(
        PayrollLine line,
        long orderCount,
        long tripCount,
        BigDecimal adjustmentTotal,
        List<PayrollAdjustmentView> adjustments
) {
}
