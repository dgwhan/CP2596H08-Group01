package com.example.logistics.accountant.repository;

import java.math.BigDecimal;

public interface PayrollPeriodTotals {
    Long getPeriodId();
    Long getStaffCount();
    BigDecimal getTotalNetPay();
}
