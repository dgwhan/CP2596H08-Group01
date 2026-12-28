package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.StaffType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;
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

    private List<@Valid BonusTierForm> bonusTiers = new ArrayList<>();

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal latePenaltyAmount;

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal failPenaltyAmount;

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal remoteOrderAmount;

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal fuelPerTripAmount;

    private AllowanceMode allowanceMode;

    @DecimalMin("0.00")
    @Digits(integer = 16, fraction = 2)
    private BigDecimal allowanceAmount;

    private List<@Valid EventAdjustmentForm> eventAdjustments = new ArrayList<>();

    /** Drivers are paid per trip, shippers per order; drops whatever does not apply. */
    public void clearFieldsOutsideStaffType() {
        if (staffType == StaffType.DRIVER) {
            perOrderAmount = BigDecimal.ZERO;
            remoteOrderAmount = null;
            latePenaltyAmount = null;
            failPenaltyAmount = null;
            removeMetric(BonusMetric.DELIVERED_ORDERS);
        } else if (staffType == StaffType.DELIVERY) {
            perTripAmount = BigDecimal.ZERO;
            fuelPerTripAmount = null;
            removeMetric(BonusMetric.COMPLETED_TRIPS);
        }
    }

    // Works on a copy because the current list may be unmodifiable.
    private void removeMetric(BonusMetric metric) {
        bonusMetrics = new ArrayList<>(bonusMetrics.stream().filter(value -> value != metric).toList());
    }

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
        FIXED_PER_PERIOD("Fixed for the monthly payroll period");

        private final String label;
        AllowanceMode(String label) { this.label = label; }
        public String getLabel() { return label; }
    }
}
