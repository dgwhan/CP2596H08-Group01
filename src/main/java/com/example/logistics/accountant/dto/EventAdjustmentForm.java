package com.example.logistics.accountant.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class EventAdjustmentForm {
    @NotBlank
    @Size(max = 80)
    private String name;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal amount;

    public EventAdjustmentForm() {}

    public EventAdjustmentForm(String name, BigDecimal amount) {
        this.name = name;
        this.amount = amount;
    }
}
