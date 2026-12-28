package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum StatementLineType {
    COD("COD collected"),
    DELIVERY_FEE("Delivery fee"),
    RETURN_FEE("Return fee"),
    CARRY_OVER("Carry-over"),
    SHIPPING_FEE("Shipping fee"),
    SURCHARGE("Surcharge"),
    DISCOUNT("Discount"),
    COMPENSATION("Compensation"),
    ADJUSTMENT("Adjustment");

    private final String label;
}
