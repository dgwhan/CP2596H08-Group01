package com.example.logistics.accountant.dto;

import com.example.logistics.common.ui.MoneyDisplay;
import com.example.logistics.entities.CodCollection;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record CodRemittanceOrderRow(String waybillNo, String collectedAt, BigDecimal amount,
                                    String amountDisplay, boolean overdue) {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(BUSINESS_ZONE);

    public static CodRemittanceOrderRow from(CodCollection collection, LocalDate businessDate) {
        LocalDate collectedDate = collection.getCollectedAt().atZone(BUSINESS_ZONE).toLocalDate();
        return new CodRemittanceOrderRow(collection.getOrder().getWaybillNo(), TIME_FORMAT.format(collection.getCollectedAt()),
                collection.getCollectedAmount(), MoneyDisplay.vndText(collection.getCollectedAmount()),
                collectedDate.isBefore(businessDate));
    }
}
