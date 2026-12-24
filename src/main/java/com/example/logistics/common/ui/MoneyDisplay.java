package com.example.logistics.common.ui;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

public final class MoneyDisplay {
    private static final Locale VIETNAM = Locale.forLanguageTag("vi-VN");

    private MoneyDisplay() { }

    public static String vnd(BigDecimal value) {
        return format(value, "₫");
    }

    public static String vndText(BigDecimal value) {
        return format(value, "đ");
    }

    private static String format(BigDecimal value, String currency) {
        if (value == null) return "—";
        NumberFormat format = NumberFormat.getIntegerInstance(VIETNAM);
        format.setGroupingUsed(true);
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value.setScale(0, RoundingMode.HALF_UP)) + " " + currency;
    }
}
