package com.example.logistics.accountant.dto;

import java.math.BigDecimal;

public record PayPolicyAdjustmentRow(String name, String type, BigDecimal amount) {
}
