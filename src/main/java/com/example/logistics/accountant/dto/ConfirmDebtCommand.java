package com.example.logistics.accountant.dto;

import java.time.LocalDate;

public record ConfirmDebtCommand(Long debtId, String decisionNo, LocalDate decisionDate) {
}
