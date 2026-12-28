package com.example.logistics.accountant.dto;

import java.math.BigDecimal;

public record DebtPaymentCommand(Long debtId, BigDecimal amount, String note) {
}
