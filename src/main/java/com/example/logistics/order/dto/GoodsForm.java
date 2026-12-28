package com.example.logistics.order.dto;

import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.entities.enums.ServiceType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Phần hàng hóa, dịch vụ và COD của một đơn. */
@Getter
@Setter
public class GoodsForm {
    @NotNull(message = "Choose the goods type.")
    protected GoodsType goodsType;
    @Size(max = 255, message = "Use at most 255 characters.")
    protected String description;
    // các mức trần giữ tổng cân thực và cân thể tích trong numeric(10,3)
    @NotNull(message = "Enter the number of packages.") @Positive(message = "Must be greater than 0.")
    @Max(value = 999, message = "At most 999 packages per order.")
    protected Integer quantity;
    @NotNull(message = "Enter the weight.") @Positive(message = "Weight must be greater than 0.")
    @DecimalMax(value = "1000", message = "At most 1000 kg per package.")
    @Digits(integer = 4, fraction = 3, message = "Use at most 3 decimals.")
    protected BigDecimal weightKg;
    @NotNull(message = "Enter the length.") @Positive(message = "Must be greater than 0.")
    @DecimalMax(value = "300", message = "At most 300 cm.")
    @Digits(integer = 3, fraction = 2, message = "Use at most 2 decimals.")
    protected BigDecimal lengthCm;
    @NotNull(message = "Enter the width.") @Positive(message = "Must be greater than 0.")
    @DecimalMax(value = "300", message = "At most 300 cm.")
    @Digits(integer = 3, fraction = 2, message = "Use at most 2 decimals.")
    protected BigDecimal widthCm;
    @NotNull(message = "Enter the height.") @Positive(message = "Must be greater than 0.")
    @DecimalMax(value = "300", message = "At most 300 cm.")
    @Digits(integer = 3, fraction = 2, message = "Use at most 2 decimals.")
    protected BigDecimal heightCm;
    @PositiveOrZero(message = "Cannot be negative.")
    @Digits(integer = 12, fraction = 0, message = "Enter a whole amount in VND.")
    protected BigDecimal declaredValue;
    protected boolean fragile;

    @NotNull(message = "Choose a service.")
    protected ServiceType serviceType;
    @PositiveOrZero(message = "COD cannot be negative.")
    @Digits(integer = 12, fraction = 0, message = "Enter a whole amount in VND.")
    protected BigDecimal codAmount; // trống là không thu hộ
}
