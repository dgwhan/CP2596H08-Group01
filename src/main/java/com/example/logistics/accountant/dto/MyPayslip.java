package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.PayrollStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record MyPayslip(Long id, Long periodId, LocalDate fromDate, LocalDate toDate,
                        LocalDate payDate, PayrollStatus periodStatus, String paymentStatus,
                        BigDecimal orderAmount, BigDecimal tripAmount, BigDecimal bonusAmount,
                        BigDecimal allowanceAmount, BigDecimal penaltyAmount, BigDecimal adjustmentTotal,
                        BigDecimal netPay, Instant paidAt, String paymentMethod,
                        List<Adjustment> adjustments) {
    public record Adjustment(BigDecimal amount, String reason) {}

    public record Page(List<MyPayslip> content, int number, int size, long totalElements, int totalPages) {}
}
