package com.example.logistics.accountant.dto;

import java.math.BigDecimal;

public record AdjustmentCommand(Long statementId, BigDecimal amount, String note, Long compensationId) { }
