package com.example.logistics.accountant.dto;

import com.example.logistics.entities.StatementLine;
import com.example.logistics.entities.enums.StatementLineType;
import java.math.BigDecimal;

public record StatementLineRow(Long id, Long orderId, String waybillNo, StatementLineType lineType,
                               BigDecimal amount, String amountDisplay, String note) {
    public static StatementLineRow from(StatementLine line) {
        return new StatementLineRow(line.getId(), line.getOrder() == null ? null : line.getOrder().getId(),
                line.getOrder() != null ? line.getOrder().getWaybillNo()
                        : line.getLineType() == StatementLineType.ADJUSTMENT ? "ADJ-" + line.getId() : "—",
                line.getLineType(), line.getAmount(), com.example.logistics.common.ui.MoneyDisplay.vndText(line.getAmount()), line.getNote());
    }
}
