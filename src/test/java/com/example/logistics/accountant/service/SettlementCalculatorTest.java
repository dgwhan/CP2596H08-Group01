package com.example.logistics.accountant.service;

import com.example.logistics.entities.enums.StatementLineType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettlementCalculatorTest {
    @Test
    void totalsIncludeAdjustmentsAndNegativeCarryOver() {
        var result = SettlementCalculator.calculate(Map.of(
                StatementLineType.COD, new BigDecimal("500000"),
                StatementLineType.DELIVERY_FEE, new BigDecimal("-30000"),
                StatementLineType.RETURN_FEE, new BigDecimal("-20000"),
                StatementLineType.ADJUSTMENT, new BigDecimal("-10000"),
                StatementLineType.CARRY_OVER, new BigDecimal("-80000")));

        assertEquals(new BigDecimal("500000"), result.totalCod());
        assertEquals(new BigDecimal("50000"), result.totalFee());
        assertEquals(new BigDecimal("360000"), result.netPayable());
    }

    @Test
    void feesCanExceedCodAndMakeNetPayableNegative() {
        var result = SettlementCalculator.calculate(Map.of(
                StatementLineType.COD, new BigDecimal("20000"),
                StatementLineType.DELIVERY_FEE, new BigDecimal("-30000"),
                StatementLineType.RETURN_FEE, new BigDecimal("-25000")));

        assertEquals(new BigDecimal("55000"), result.totalFee());
        assertEquals(new BigDecimal("-35000"), result.netPayable());
    }
}
