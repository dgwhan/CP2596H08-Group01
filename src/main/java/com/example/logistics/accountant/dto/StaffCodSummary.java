package com.example.logistics.accountant.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** A staff member's pending COD totals for the accountant list. */
public record StaffCodSummary(Long staffId, String code, String fullName, Long orderCount,
                              Instant oldest, BigDecimal total) {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter OLDEST_FORMAT = DateTimeFormatter.ofPattern("dd/MM HH:mm")
            .withZone(BUSINESS_ZONE);

    /** Returns the oldest collection time in the business timezone. */
    public String oldestLabel() {
        return OLDEST_FORMAT.format(oldest);
    }

    /** Whether this staff member has an unremitted COD order collected before today. */
    public boolean isOverdue() {
        return oldest.isBefore(LocalDate.now(BUSINESS_ZONE).atStartOfDay(BUSINESS_ZONE).toInstant());
    }
}
