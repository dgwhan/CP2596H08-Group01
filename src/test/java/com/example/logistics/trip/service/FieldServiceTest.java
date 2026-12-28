package com.example.logistics.trip.service;

import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.fleet.service.ResourceHistoryService;
import com.example.logistics.order.service.OrderStatusService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FieldServiceTest {
    private final TripService tripService = mock(TripService.class);
    private final TripRepository trips = mock(TripRepository.class);
    private final TripShipmentRepository stops = mock(TripShipmentRepository.class);
    private final ShipmentOrderRepository orders = mock(ShipmentOrderRepository.class);
    private final OrderStatusService orderStatus = mock(OrderStatusService.class);
    private final ScanEventRepository scans = mock(ScanEventRepository.class);
    private final DeliveryAttemptRepository attempts = mock(DeliveryAttemptRepository.class);
    private final CodCollectionRepository cods = mock(CodCollectionRepository.class);
    private final FieldService service = new FieldService(tripService, trips, stops, orders, orderStatus, scans, attempts,
            mock(DeliveryProofRepository.class), cods, mock(DocumentStore.class), mock(ResourceHistoryService.class));

    private final ShipmentOrder order = new ShipmentOrder();
    private final TripShipment stop = new TripShipment();
    private final Trip trip = new Trip();
    private final StaffProfile me = new StaffProfile();

    @BeforeEach
    void setUp() {
        me.setId(2L);
        Vehicle vehicle = new Vehicle();
        vehicle.setId(3L);
        vehicle.setStatus(VehicleStatus.IN_USE);
        trip.setId(1L);
        trip.setPrimaryStaff(me);
        trip.setVehicle(vehicle);
        trip.setStatus(TripStatus.IN_PROGRESS);
        order.setId(5L);
        order.setWaybillNo("KG1");
        stop.setId(7L);
        stop.setTrip(trip);
        stop.setOrder(order);
        stop.setStopStatus(TripStopStatus.PENDING);
        when(tripService.staffOf("me@test")).thenReturn(me);
        when(trips.lockById(1L)).thenReturn(Optional.of(trip));
        when(trips.lockVehicle(3L)).thenReturn(Optional.of(vehicle));
        when(stops.findById(7L)).thenReturn(Optional.of(stop));
        when(orders.lockByWaybillNo("KG1")).thenReturn(Optional.of(order));
    }

    @Test
    void onlyTheThirdFailedPickupCancelsTheOrder() {
        order.setStatus(OrderStatus.CONFIRMED);
        when(scans.countByOrderIdAndScanTypeAndScanResult(5L, ScanType.PICKUP, ScanResult.FAILED)).thenReturn(2);
        service.pickupFailed("me@test", 1L, 7L, "Nobody there");
        verify(orderStatus).addNote(eq(order), any(), eq("Pickup attempt 2 of 3 failed: Nobody there"));
        verify(orderStatus, never()).move(any(), any(), any(), any());
        assertThat(stop.getStopStatus()).isEqualTo(TripStopStatus.SKIPPED);

        trip.setStatus(TripStatus.IN_PROGRESS);
        stop.setStopStatus(TripStopStatus.PENDING);
        when(scans.countByOrderIdAndScanTypeAndScanResult(5L, ScanType.PICKUP, ScanResult.FAILED)).thenReturn(3);
        service.pickupFailed("me@test", 1L, 7L, "Nobody there");
        verify(orderStatus).move(eq(order), eq(OrderStatus.CANCELLED), any(), contains("cancelled"));
    }

    @Test
    void thirdFailedDeliveryReturnsTheParcel() {
        order.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        order.setFailedAttempts((short) 1);
        service.deliveryFailed("me@test", 1L, 7L, FailReason.WRONG_ADDRESS, null);
        verify(orderStatus).move(eq(order), eq(OrderStatus.DELIVERY_FAILED), any(), contains("2 of 3"));

        trip.setStatus(TripStatus.IN_PROGRESS);
        stop.setStopStatus(TripStopStatus.PENDING);
        service.deliveryFailed("me@test", 1L, 7L, FailReason.WRONG_ADDRESS, null);
        verify(orderStatus).move(eq(order), eq(OrderStatus.RETURNING), any(), contains("3 of 3"));
    }

    @Test
    void codOrderNeedsTheCollectedAmountAndAPhoto() {
        order.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        order.setCodAmount(new BigDecimal("100000"));
        MockMultipartFile photo = new MockMultipartFile("photo", "a.jpg", "image/jpeg", new byte[]{1});
        assertThatThrownBy(() -> service.delivered("me@test", 1L, 7L, null, photo)).hasMessageContaining("COD");
        assertThatThrownBy(() -> service.delivered("me@test", 1L, 7L, BigDecimal.TEN, null)).hasMessageContaining("photo");
        verifyNoInteractions(orderStatus, cods, attempts);
    }

    @Test
    void onlyTheCrewCanWorkOnATripAndAStopIsDoneOnce() {
        order.setStatus(OrderStatus.CONFIRMED);
        StaffProfile other = new StaffProfile();
        other.setId(9L);
        when(tripService.staffOf("other@test")).thenReturn(other);
        assertThatThrownBy(() -> service.pickedUp("other@test", 1L, 7L)).hasMessageContaining("not found");

        stop.setStopStatus(TripStopStatus.COMPLETED);
        assertThatThrownBy(() -> service.pickedUp("me@test", 1L, 7L)).hasMessageContaining("already done");
        verifyNoInteractions(orderStatus);
    }
}
