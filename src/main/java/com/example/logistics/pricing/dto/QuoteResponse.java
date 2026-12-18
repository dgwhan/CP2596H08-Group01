package com.example.logistics.pricing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record QuoteResponse(
        String quoteId,
        String currency,
        PriceTableInfo priceTable,
        Route route,
        Weights weights,
        long transportFeeVnd,
        List<FeeLine> feeLines,
        long discountVnd,
        Tax tax,
        long totalVnd,
        List<String> warnings
) {
    public record PriceTableInfo(Long id, String code, LocalDate effectiveFrom,
                                 LocalDate effectiveTo, Integer volumetricDivisor) {}
    public record Route(String fromZoneCode, String toZoneCode) {}
    public record Weights(BigDecimal actualKg, BigDecimal volumetricKg, BigDecimal chargeableKg) {}
    public record FeeLine(String code, String name, String lineType, String calculationType,
                          Long basisVnd, BigDecimal rateValue, long amountVnd) {}
    public record Tax(Boolean included, BigDecimal ratePercent, Long amountVnd) {}
}
