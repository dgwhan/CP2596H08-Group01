package com.example.logistics.accountant.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RemittanceCommand(Long staffId, BigDecimal receivedTotal, BigDecimal expectedShown, LocalDate businessDate) {
}
