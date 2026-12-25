package com.example.logistics.complaint.dto;

import com.example.logistics.entities.enums.ComplaintType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class ComplaintForm {
    @NotNull(message = "Choose the complaint type.")
    private ComplaintType type;
    @NotBlank(message = "Describe the problem.") @Size(max = 1000, message = "Use at most 1000 characters.")
    private String description;
    @NotNull(message = "Enter the amount, or 0 if you ask for none.") @PositiveOrZero(message = "Cannot be negative.")
    @Digits(integer = 12, fraction = 0, message = "Enter a whole amount in VND.")
    private BigDecimal claimAmount;
}
