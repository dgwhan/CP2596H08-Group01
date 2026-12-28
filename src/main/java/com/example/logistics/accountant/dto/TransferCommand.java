package com.example.logistics.accountant.dto;

import java.time.LocalDate;

public record TransferCommand(Long statementId, String transferRef, LocalDate paidDate) { }
