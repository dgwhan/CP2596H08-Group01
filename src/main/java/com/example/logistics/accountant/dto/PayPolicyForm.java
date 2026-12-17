package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.StaffType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class PayPolicyForm {
    @NotNull
    private StaffType staffType;

    @NotNull
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate effectiveFrom;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate effectiveTo;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal perOrderAmount;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal perTripAmount;

    private List<BonusMetric> bonusMetrics = new ArrayList<>();

    @Min(1)
    private Integer bonusThreshold;

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal bonusAmount;

    private AllowanceMode allowanceMode;

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal allowanceAmount;

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal penaltyFailAmount;

    private boolean penaltyFailEnabled;

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal penaltyLateAmount;

    private boolean penaltyLateEnabled;

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal penaltyViolationAmount;

    private boolean penaltyViolationEnabled;

    public enum BonusMetric {
        DELIVERED_ORDERS("Successfully delivered orders"),
        COMPLETED_TRIPS("Completed trips"),
        WORKED_SHIFTS("Worked shifts");

        private final String label;
        BonusMetric(String label) { this.label = label; }
        public String getLabel() { return label; }
    }

    public enum AllowanceMode {
        PER_SHIFT("For each worked shift"),
        FIXED_PER_PERIOD("Fixed for the pay period");

        private final String label;
        AllowanceMode(String label) { this.label = label; }
        public String getLabel() { return label; }
    }
}
