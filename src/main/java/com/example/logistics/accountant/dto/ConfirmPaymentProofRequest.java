package com.example.logistics.accountant.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ConfirmPaymentProofRequest(BigDecimal amount, LocalDate transactionDate, String bankReference, Long version) { }
