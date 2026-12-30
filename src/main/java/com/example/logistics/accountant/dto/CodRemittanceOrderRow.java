package com.example.logistics.accountant.dto;

import com.example.logistics.common.ui.MoneyDisplay;
import com.example.logistics.entities.CodCollection;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record CodRemittanceOrderRow(
        Long orderId,
        String waybillNo,
        String collectedAt,
        BigDecimal amount,
        String amountDisplay,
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
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(BUSINESS_ZONE);

    public static CodRemittanceOrderRow from(CodCollection collection, LocalDate businessDate) {
        var order = collection.getOrder();
        LocalDate collectedDate = collection.getCollectedAt().atZone(BUSINESS_ZONE).toLocalDate();
        return new CodRemittanceOrderRow(
                order.getId(),
                order.getWaybillNo(),
                TIME_FORMAT.format(collection.getCollectedAt()),
                collection.getCollectedAmount(),
                MoneyDisplay.vndText(collection.getCollectedAmount()),
                collectedDate.isBefore(businessDate),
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
