package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.StaffType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class PayrollPeriodForm {
    @NotNull
    private PeriodType periodType = PeriodType.WEEKLY;
    @NotNull
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fromDate;
    @NotNull
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate toDate;
    @NotEmpty
    private List<Long> staffIds = new ArrayList<>();

    public enum PeriodType {
        WEEKLY("Weekly"), MONTHLY("Monthly");
        private final String label;
        PeriodType(String label) { this.label = label; }
        public String getLabel() { return label; }
    }
}
