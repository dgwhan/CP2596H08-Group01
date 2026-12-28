package com.example.logistics.order;

import com.example.logistics.entities.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import static com.example.logistics.entities.enums.OrderStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

class OrderStatusTest {
    @Test
    void ordersCannotSkipStepsOrLeaveAFinalStatus() {
        assertThat(CONFIRMED.canMoveTo(PICKED_UP)).isTrue();
        assertThat(CONFIRMED.canMoveTo(DELIVERED)).isFalse();
        assertThat(PICKED_UP.canMoveTo(CANCELLED)).isFalse();
        assertThat(PICKED_UP.canMoveTo(OUT_FOR_DELIVERY)).isFalse();
        assertThat(OUT_FOR_DELIVERY.canMoveTo(RETURNING)).isTrue();
        assertThat(DELIVERY_FAILED.canMoveTo(RETURNING)).isTrue();
        assertThat(CONFIRMED.canMoveTo(RETURNING)).isFalse();
        for (OrderStatus to : OrderStatus.values()) {
            assertThat(DELIVERED.canMoveTo(to)).isFalse();
            assertThat(RETURNED.canMoveTo(to)).isFalse();
            assertThat(CANCELLED.canMoveTo(to)).isFalse();
        }
    }
}
