package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.StaffType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

import java.time.YearMonth;

@Getter
@Setter
public class PayrollPeriodForm {
    @NotBlank
    @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "Choose a valid payroll month.")
    private String month = YearMonth.now().toString();

    @NotNull
    private StaffType staffType;

    public enum PeriodType {
        WEEKLY("Weekly"), MONTHLY("Monthly");
        private final String label;
        PeriodType(String label) { this.label = label; }
        public String getLabel() { return label; }
    }
}
