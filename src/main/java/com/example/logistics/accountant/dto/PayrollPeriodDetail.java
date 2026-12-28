package com.example.logistics.accountant.dto;

import com.example.logistics.entities.PayrollPeriod;

import java.math.BigDecimal;
import java.util.List;

public record PayrollPeriodDetail(PayrollPeriod period, List<PayrollLineDetail> lines, BigDecimal totalNetPay,
                                  String createdByEmail) {
}
