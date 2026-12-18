package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Loại hàng của đơn. PricingService dùng tên làm điều kiện phụ phí, nên BULKY phải trùng mã trong bảng phụ phí. */
@Getter
@RequiredArgsConstructor
public enum GoodsType {
    GENERAL("General goods"),
    DOCUMENT("Documents"),
    CLOTHING("Clothing"),
    ELECTRONICS("Electronics"),
    FOOD("Food"),
    BULKY("Bulky goods");

    private final String label;
}
