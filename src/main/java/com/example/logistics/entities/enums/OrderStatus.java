package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum OrderStatus {
    DRAFT("Draft"),
    PENDING("Pending"),
    CONFIRMED("Confirmed"),
    PICKED_UP("Picked up"),
    IN_TRANSIT("In transit"),
    OUT_FOR_DELIVERY("Out for delivery"),
    DELIVERED("Delivered"),
    DELIVERY_FAILED("Delivery failed"),
    RETURNING("Returning"),
    RETURNED("Returned"),
    CANCELLED("Cancelled"),
    REJECTED("Rejected");

    private final String label;

    /** Sender còn tự sửa được. Từ Đã xác nhận trở đi phải đi theo SND-3. */
    public boolean isEditable() {
        return this == DRAFT || this == PENDING;
    }

    /** Chỉ in nhãn sau khi Dispatcher xác nhận. */
    public boolean hasLabel() {
        return this != DRAFT && this != PENDING && this != REJECTED && this != CANCELLED;
    }

    /** Vòng đời đơn: chỉ được đi theo các bước này. */
    public boolean canMoveTo(OrderStatus to) {
        return switch (this) {
            case DRAFT -> to == PENDING || to == CANCELLED;
            case PENDING -> to == CONFIRMED || to == REJECTED || to == CANCELLED;
            case CONFIRMED -> to == PICKED_UP || to == CANCELLED;
            // Đang hoàn: Sender xin hoàn sớm và Dispatcher đồng ý
            case PICKED_UP -> to == IN_TRANSIT || to == RETURNING;
            case IN_TRANSIT, DELIVERY_FAILED -> to == OUT_FOR_DELIVERY || to == RETURNING;
            case OUT_FOR_DELIVERY -> to == DELIVERED || to == DELIVERY_FAILED || to == RETURNING;
            case RETURNING -> to == RETURNED;
            case DELIVERED, RETURNED, CANCELLED, REJECTED -> false;
        };
    }
}
