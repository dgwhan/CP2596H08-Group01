package com.example.logistics.sender.dto;

import com.example.logistics.entities.Surcharge;
import com.example.logistics.entities.enums.CalcType;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.pricing.service.PricingService;

import java.util.Arrays;
import java.util.Locale;

/** Phụ phí diễn đạt bằng lời cho Sender, theo đúng cơ sở tính của PricingService. */
public record SurchargeLine(String name, String when, String amount, String basis) {
    public static SurchargeLine of(Surcharge s) {
        String condition = PricingService.normalizeCondition(s.getConditionType());
        String when = switch (condition) {
            case "ALWAYS" -> "Every order";
            case "COD" -> "Orders with COD";
            case "FRAGILE" -> "Fragile parcels";
            case "REMOTE_AREA" -> "Delivery to a remote area";
            default -> Arrays.stream(GoodsType.values()).filter(g -> g.name().equals(condition))
                    .map(GoodsType::getLabel).findFirst().orElse(condition);
        };
        if (s.getCalcType() == CalcType.FIXED) {
            return new SurchargeLine(s.getName(), when, String.format(Locale.US, "%,.0f ₫", s.getValue()), "per order");
        }
        return new SurchargeLine(s.getName(), when, s.getValue().stripTrailingZeros().toPlainString() + "%",
                condition.equals("COD") ? "of the COD amount" : "of the shipping price");
    }
}
