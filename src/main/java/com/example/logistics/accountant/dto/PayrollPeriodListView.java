package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.StaffType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

public record PayrollPeriodListView(
        List<PayrollPeriodRow> periods,
        boolean hasAnyPeriods,
        long periodCount,
        long staffCount,
        long uncalculatedCount,
        BigDecimal netPayTotal,
        Set<StaffType> staffTypesWithPolicies) {
}
