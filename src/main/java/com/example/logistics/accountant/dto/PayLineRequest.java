package com.example.logistics.accountant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public record PayLineRequest(
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paidDate,
        @NotBlank @Size(max = 20) String method,
        @NotBlank @Size(max = 50) String reference) {}
