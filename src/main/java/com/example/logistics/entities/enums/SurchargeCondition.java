package com.example.logistics.entities.enums;

public enum SurchargeCondition {
    /**Luôn áp dụng cho mọi đơn hàng thuộc bảng giá.*/
    ALWAYS,
    /**Áp dụng cho đơn hàng có thu hộ tiền (COD).*/
    COD,
    /**Áp dụng cho đơn hàng có hàng dễ vỡ.*/
    FRAGILE,
    /**Áp dụng khi địa chỉ giao thuộc danh sách vùng xa đã cấu hình.*/
    REMOTE_AREA
}