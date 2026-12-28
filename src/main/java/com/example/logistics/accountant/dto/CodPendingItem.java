package com.example.logistics.accountant.dto;

import com.example.logistics.entities.CodCollection;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** A pending COD row shown in staff detail. */
public record CodPendingItem(Long id, String waybillNo, String collectedAtLabel,
                             BigDecimal collectedAmount, boolean overdue) {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter COLLECTED_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(BUSINESS_ZONE);

    /** Maps a COD entity to the read-only detail row. */
    public static CodPendingItem from(CodCollection collection) {
        return new CodPendingItem(collection.getId(), collection.getOrder().getWaybillNo(),
                COLLECTED_FORMAT.format(collection.getCollectedAt()), collection.getCollectedAmount(),
                collection.getCollectedAt().isBefore(LocalDate.now(BUSINESS_ZONE)
                        .atStartOfDay(BUSINESS_ZONE).toInstant()));
    }
}
