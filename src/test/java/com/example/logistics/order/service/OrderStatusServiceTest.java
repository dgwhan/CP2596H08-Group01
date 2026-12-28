package com.example.logistics.order.service;

import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStatusServiceTest extends OrderServiceFixture {
    @Test
    void dispatcherDecidesOnceAndRejectNeedsReason() {
        ShipmentOrder o = existing(OrderStatus.PENDING);
        assertThatThrownBy(() -> statuses.reject("dsp@test", "KG1", " ")).hasMessageContaining("Reason");
        statuses.confirm("dsp@test", "KG1");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThatThrownBy(() -> statuses.reject("dsp@test", "KG1", "late")).hasMessageContaining("no longer waiting");
    }
}
