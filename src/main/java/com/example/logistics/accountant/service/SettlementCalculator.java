package com.example.logistics.accountant.service;

import com.example.logistics.entities.enums.StatementLineType;
import java.math.BigDecimal;
import java.util.Map;

public final class SettlementCalculator {
    public record Totals(BigDecimal totalCod, BigDecimal totalFee, BigDecimal netPayable) { }

    private SettlementCalculator() { }

    public static Totals calculate(Map<StatementLineType, BigDecimal> totals) {
        BigDecimal cod = amount(totals, StatementLineType.COD);
        BigDecimal delivery = amount(totals, StatementLineType.DELIVERY_FEE);
        BigDecimal returns = amount(totals, StatementLineType.RETURN_FEE);
        BigDecimal adjustment = amount(totals, StatementLineType.ADJUSTMENT);
        BigDecimal carry = amount(totals, StatementLineType.CARRY_OVER);
        BigDecimal fee = delivery.add(returns).negate();
        return new Totals(cod, fee, cod.subtract(fee).add(adjustment).add(carry));
    }

    private static BigDecimal amount(Map<StatementLineType, BigDecimal> totals, StatementLineType type) {
        return totals.getOrDefault(type, BigDecimal.ZERO);
    }
}
