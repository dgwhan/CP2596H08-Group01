package com.example.logistics.accountant.dto;

import com.example.logistics.entities.CodCollection;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** A pending COD row shown in staff detail. */
public record CodPendingItem(
        Long id,
        Long orderId,
        String waybillNo,
        String collectedAtLabel,
        BigDecimal collectedAmount,
        boolean overdue,
        String orderStatus,
        String serviceType,
        String pickupContact,
        String pickupPhone,
        String pickupAddressLine,
        String recipientName,
        String recipientPhone,
        String deliveryAddressLine,
        BigDecimal codAmount,
        BigDecimal shippingFee,
        BigDecimal totalFee,
        String feeSettlement
) {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter COLLECTED_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(BUSINESS_ZONE);

    /** Maps a COD entity to the read-only detail row. */
    public static CodPendingItem from(CodCollection collection) {
        var order = collection.getOrder();
        return new CodPendingItem(
                collection.getId(),
                order.getId(),
                order.getWaybillNo(),
                COLLECTED_FORMAT.format(collection.getCollectedAt()),
                collection.getCollectedAmount(),
                collection.getCollectedAt().isBefore(LocalDate.now(BUSINESS_ZONE)
                        .atStartOfDay(BUSINESS_ZONE).toInstant()),
                order.getStatus() != null ? order.getStatus().name() : "—",
                order.getServiceType() != null ? order.getServiceType().name() : "—",
                order.getPickupContact(),
                order.getPickupPhone(),
                order.getPickupAddressLine(),
                order.getRecipientName(),
                order.getRecipientPhone(),
                order.getDeliveryAddressLine(),
                order.getCodAmount(),
                order.getShippingFee(),
                order.getTotalFee(),
                order.getFeeSettlement() != null ? order.getFeeSettlement().name() : "—"
        );
    }
}
