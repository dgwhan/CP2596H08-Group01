package com.example.logistics.pricing.dto;

import com.example.logistics.entities.enums.ServiceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public record QuoteRequest(
        @NotBlank String pickupWardCode,
        @NotBlank String pickupAddressLine,
        @NotBlank String deliveryWardCode,
        @NotBlank String deliveryAddressLine,
        @NotNull LocalDate pickupDate,
        String pickupSlot,
        @NotNull ServiceType serviceType,
        @NotEmpty List<@Valid Item> items,
        Set<String> requirements,
        @NotNull @PositiveOrZero BigDecimal codAmountVnd
) {
    public record Item(
            @NotBlank String itemType,
            @NotNull @Positive Integer quantity,
            @NotNull @Positive BigDecimal weightKg,
            @NotNull @Positive BigDecimal lengthCm,
            @NotNull @Positive BigDecimal widthCm,
            @NotNull @Positive BigDecimal heightCm,
            @PositiveOrZero BigDecimal declaredValueVnd
    ) {}
}
