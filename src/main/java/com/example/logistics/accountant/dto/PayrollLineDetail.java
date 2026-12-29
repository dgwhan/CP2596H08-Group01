package com.example.logistics.accountant.dto;

import com.example.logistics.entities.PayrollLine;

import java.math.BigDecimal;
import java.util.List;

public record PayrollLineDetail(
        PayrollLine line,
        long orderCount,
        long tripCount,
        BigDecimal adjustmentTotal,
        List<PayrollAdjustmentView> adjustments) {
    public BigDecimal grossPay() {
        return line.getOrderAmount().add(line.getTripAmount()).add(line.getBonusAmount())
                .add(line.getAllowanceAmount());
    }

    public BigDecimal netPay() {
        return line.getNetPay();
    }

    public BigDecimal penaltyAmount() {
        return line.getPenaltyAmount();
    }
}
