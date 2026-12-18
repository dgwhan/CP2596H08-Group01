package com.example.logistics.tracking.service;

import com.example.logistics.entities.Province;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.tracking.dto.TrackingView;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackingServiceTest {
    @Mock ShipmentOrderRepository orders;
    @InjectMocks TrackingService service;

    private static WardCatalog ward(String name, String province) {
        Province p = new Province();
        p.setName(province);
        WardCatalog w = new WardCatalog();
        w.setName(name);
        w.setProvince(p);
        return w;
    }

    private static ShipmentOrder order() {
        ShipmentOrder o = new ShipmentOrder();
        o.setWaybillNo("KG123");
        o.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        o.setRecipientPhone("0912345421");
        o.setPickupWard(ward("Phường Cầu Giấy", "Hà Nội"));
        o.setDeliveryWard(ward("Phường Bến Nghé", "TP. Hồ Chí Minh"));
        ReflectionTestUtils.setField(o, "updatedAt", Instant.parse("2026-12-06T02:40:00Z")); // updatedAt không có setter
        return o;
    }

    @Test
    void findsOrderAndHidesPrivateData() {
        when(orders.findByWaybillNo("KG123")).thenReturn(Optional.of(order()));

        TrackingView v = service.find("  kg123 ").orElseThrow(); // tự cắt khoảng trắng và viết hoa

        assertThat(v.waybillCode()).isEqualTo("KG123");
        assertThat(v.statusLabel()).isEqualTo("Out for delivery");
        assertThat(v.originArea()).isEqualTo("Phường Cầu Giấy, Hà Nội");
        assertThat(v.destinationArea()).isEqualTo("Phường Bến Nghé, TP. Hồ Chí Minh");
        assertThat(v.receiverPhoneMasked()).isEqualTo("09•• ••• 421");
        assertThat(v.updatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 6, 9, 40)); // giờ Việt Nam
        assertThat(v.events()).hasSize(1);
    }

    @Test
    void unknownCodeReturnsEmpty() {
        when(orders.findByWaybillNo("KG404")).thenReturn(Optional.empty());
        assertThat(service.find("KG404")).isEmpty();
    }

    @Test
    void draftOrderIsNotPublic() {
        ShipmentOrder draft = order();
        draft.setStatus(OrderStatus.DRAFT);
        when(orders.findByWaybillNo("KG123")).thenReturn(Optional.of(draft));
        assertThat(service.find("KG123")).isEmpty();
    }

    @Test
    void blankCodeDoesNotHitDatabase() {
        assertThat(service.find("  ")).isEmpty();
        assertThat(service.find(null)).isEmpty();
        verifyNoInteractions(orders);
    }

    @Test
    void shortPhoneIsFullyMasked() {
        assertThat(TrackingService.maskPhone("123")).isEqualTo("•••");
        assertThat(TrackingService.maskPhone(null)).isEqualTo("•••");
    }
}
