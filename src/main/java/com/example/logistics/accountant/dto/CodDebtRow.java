package com.example.logistics.accountant.dto;

import com.example.logistics.entities.StaffCodDebt;
import com.example.logistics.entities.enums.DebtStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CodDebtRow(Long id, String employeeCode, String staffName, String remittanceNo,
                         BigDecimal amount, BigDecimal remaining, DebtStatus status,
                         LocalDate createdDate, long ageDays) {
    public static CodDebtRow from(StaffCodDebt debt, LocalDate today) {
        LocalDate created = debt.getCreatedAt().atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
        return new CodDebtRow(debt.getId(), debt.getStaff().getEmployeeCode(), debt.getStaff().getFullName(),
                debt.getRemittance() == null ? "" : debt.getRemittance().getRemittanceNo(), debt.getAmount(),
                debt.getRemaining(), debt.getStatus(), created, Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(created, today)));
    }
}
