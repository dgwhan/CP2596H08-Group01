package com.example.logistics.accountant.dto;

import com.example.logistics.entities.PayrollPeriod;
import java.math.BigDecimal;

public record PayrollPeriodRow(PayrollPeriod period, long staffCount, BigDecimal totalNetPay,
                               String createdByEmail, boolean overdue) {
}
