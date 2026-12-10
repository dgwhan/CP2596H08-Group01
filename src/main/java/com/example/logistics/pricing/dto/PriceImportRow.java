package com.example.logistics.pricing.dto;

import com.example.logistics.entities.enums.ServiceType;

import java.math.BigDecimal;

public record PriceImportRow(int rowNumber, Long fromZoneId, Long toZoneId, ServiceType serviceType,
                             BigDecimal weightFromKg, BigDecimal weightToKg,
                             BigDecimal basePrice, BigDecimal extraPricePerKg) {

}