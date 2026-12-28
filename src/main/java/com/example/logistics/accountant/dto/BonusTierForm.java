package com.example.logistics.accountant.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class BonusTierForm {
    @Min(1)
    @Max(99_999)
    private Integer threshold;

    @DecimalMin("0.00")
    @Digits(integer = 12, fraction = 2)
    private BigDecimal amount;
}