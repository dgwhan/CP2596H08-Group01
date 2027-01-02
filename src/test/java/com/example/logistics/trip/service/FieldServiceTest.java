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
import java.time.LocalDate;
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
    private final DeliveryProofRepository proofs = mock(DeliveryProofRepository.class);
    private final DocumentStore documents = mock(DocumentStore.class);
    private final IncidentService incidents = mock(IncidentService.class);
    private final FieldService service = new FieldService(tripService, trips, stops, orders, orderStatus, scans, attempts,
            proofs, cods, documents, mock(ResourceHistoryService.class), incidents);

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
    void pickupNeedsTheRightLabelAndEveryPackage() {
        order.setStatus(OrderStatus.CONFIRMED);
        order.setPackageCount((short) 2);
        order.setPickupDate(LocalDate.now().minusDays(1));
        order.setPickupSlot(PickupSlot.MORNING);
        assertThatThrownBy(() -> service.pickedUp("me@test", 1L, 7L, "KG2", 2)).hasMessageContaining("does not match");
        assertThatThrownBy(() -> service.pickedUp("me@test", 1L, 7L, "KG1", 1)).hasMessageContaining("has 2 packages");
        verifyNoInteractions(orderStatus);

        service.pickedUp("me@test", 1L, 7L, " kg1 ", 2);
        verify(orderStatus).move(eq(order), eq(OrderStatus.PICKED_UP), any(), contains("later than"));
    }

    @Test
    void pickupIsLateOnlyAfterItsSlotAndBeforeItIsPickedUp() {
        order.setStatus(OrderStatus.CONFIRMED);
        order.setPickupDate(LocalDate.now().plusDays(2));
        assertThat(order.isPickupLate()).isFalse();
        order.setPickupDate(LocalDate.now().minusDays(2));
        assertThat(order.isPickupLate()).isTrue();
        order.setStatus(OrderStatus.PICKED_UP);
        assertThat(order.isPickupLate()).isFalse();
    }

    @Test
    void firstFailedDeliveryWaitsForRedeliveryAndDoesNotCollectCod() {
        order.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        order.setFailedAttempts((short) 0);
        service.deliveryFailed("me@test", 1L, 7L, FailReason.CUSTOMER_UNAVAILABLE, null, null, null, null);
        assertThat(order.getFailedAttempts()).isEqualTo((short) 1);
        verify(orderStatus).move(eq(order), eq(OrderStatus.DELIVERY_FAILED), any(), contains("1 of 3"));
        verifyNoInteractions(cods, incidents);
        assertThat(stop.getStopStatus()).isEqualTo(TripStopStatus.SKIPPED);
    }

    @Test
    void returnCompletesWithoutCollectingCod() {
        order.setStatus(OrderStatus.RETURNING);
        order.setCodAmount(new BigDecimal("100000"));
        service.returned("me@test", 1L, 7L);
        verify(orderStatus).move(eq(order), eq(OrderStatus.RETURNED), any(), isNull());
        verifyNoInteractions(cods, attempts);
        assertThat(stop.getStopStatus()).isEqualTo(TripStopStatus.COMPLETED);
    }

    @Test
    void failedReturnKeepsParcelReturning() {
        order.setStatus(OrderStatus.RETURNING);
        service.returnFailed("me@test", 1L, 7L, "Sender unavailable");
        verify(orderStatus).addNote(eq(order), any(), contains("Sender unavailable"));
        verify(orderStatus, never()).move(any(), any(), any(), any());
        verifyNoInteractions(cods);
        assertThat(stop.getStopStatus()).isEqualTo(TripStopStatus.SKIPPED);
    }

    @Test
    void thirdFailedDeliveryReturnsTheParcel() {
        order.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        order.setFailedAttempts((short) 1);
        MockMultipartFile photo = new MockMultipartFile("photo", "a.jpg", "image/jpeg", new byte[]{1});
        when(documents.save(photo)).thenReturn("a.jpg");
        when(attempts.save(any())).thenAnswer(i -> i.getArgument(0));
        service.deliveryFailed("me@test", 1L, 7L, FailReason.WRONG_ADDRESS, null, null, null, null);
        verify(orderStatus).move(eq(order), eq(OrderStatus.DELIVERY_FAILED), any(), contains("2 of 3"));
        verifyNoInteractions(incidents);
        verifyNoInteractions(proofs); // ảnh không bắt buộc

        trip.setStatus(TripStatus.IN_PROGRESS);
        stop.setStopStatus(TripStopStatus.PENDING);
        service.deliveryFailed("me@test", 1L, 7L, FailReason.WRONG_ADDRESS, null, photo, new BigDecimal("10.5"), new BigDecimal("999"));
        verify(orderStatus).move(eq(order), eq(OrderStatus.RETURNING), any(), contains("3 of 3"));
        verify(proofs).save(argThat(p -> "a.jpg".equals(p.getFileUrl()) && p.getAttempt().getAttemptNo() == 3
                && p.getLat() == null)); // tọa độ sai thì bỏ, không chặn giao hàng
        verify(incidents).onTrip(eq("DELIVERY_FAILED"), any(), eq(order), eq(trip), contains("3 of 3"));
    }

    @Test
    void codOrderNeedsTheCollectedAmountAndAPhoto() {
        order.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        order.setCodAmount(new BigDecimal("100000"));
        MockMultipartFile photo = new MockMultipartFile("photo", "a.jpg", "image/jpeg", new byte[]{1});
        assertThatThrownBy(() -> service.delivered("me@test", 1L, 7L, null, photo, null, null)).hasMessageContaining("COD");
        assertThatThrownBy(() -> service.delivered("me@test", 1L, 7L, BigDecimal.TEN, null, null, null)).hasMessageContaining("photo");
        verifyNoInteractions(orderStatus, cods, attempts);
    }

    @Test
    void successfulDeliveryRecordsProofActualCodAndDeliveringStaff() {
        order.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        order.setCodAmount(new BigDecimal("100000"));
        MockMultipartFile photo = new MockMultipartFile("photo", "a.jpg", "image/jpeg", new byte[]{1});
        when(documents.save(photo)).thenReturn("stored.jpg");
        when(attempts.save(any())).thenAnswer(i -> i.getArgument(0));

        service.delivered("me@test", 1L, 7L, new BigDecimal("95000"), photo,
                new BigDecimal("10.123456"), new BigDecimal("106.123456"));

        verify(proofs).save(argThat(p -> "PHOTO".equals(p.getProofType()) && "stored.jpg".equals(p.getFileUrl())
                && new BigDecimal("10.123456").equals(p.getLat()) && new BigDecimal("106.123456").equals(p.getLng())));
        verify(cods).save(argThat(c -> c.getOrder() == order && c.getStaff() == me
                && c.getStatus() == CodStatus.PENDING && c.getCollectedAmount().compareTo(new BigDecimal("95000")) == 0
                && c.getDiffAmount().compareTo(new BigDecimal("-5000")) == 0));
        assertThat(order.getDeliveredBy()).isSameAs(me);
        verify(orderStatus).move(eq(order), eq(OrderStatus.DELIVERED), any(), isNull());
        assertThat(stop.getStopStatus()).isEqualTo(TripStopStatus.COMPLETED);
    }

    @Test
    void nonCodDeliveryWorksWithoutLocationOrCollection() {
        order.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        MockMultipartFile photo = new MockMultipartFile("photo", "a.png", "image/png", new byte[]{1});
        when(attempts.save(any())).thenAnswer(i -> i.getArgument(0));
        service.delivered("me@test", 1L, 7L, null, photo, null, null);
        verify(proofs).save(argThat(p -> p.getLat() == null && p.getLng() == null));
        verifyNoInteractions(cods);
        assertThat(order.getDeliveredBy()).isSameAs(me);
    }

    @Test
    void deliveryRejectsDocumentsAndInvalidCod() {
        order.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        order.setCodAmount(new BigDecimal("100000"));
        MockMultipartFile pdf = new MockMultipartFile("photo", "a.pdf", "application/pdf", new byte[]{1});
        assertThatThrownBy(() -> service.delivered("me@test", 1L, 7L, BigDecimal.TEN, pdf, null, null))
                .hasMessageContaining("PNG or JPG");
        MockMultipartFile photo = new MockMultipartFile("photo", "a.jpg", "image/jpeg", new byte[]{1});
        assertThatThrownBy(() -> service.delivered("me@test", 1L, 7L, new BigDecimal("1.5"), photo, null, null))
                .hasMessageContaining("COD");
        verifyNoInteractions(cods, proofs, orderStatus);
    }

    @Test
    void onlyTheCrewCanWorkOnATripAndAStopIsDoneOnce() {
        order.setStatus(OrderStatus.CONFIRMED);
        StaffProfile other = new StaffProfile();
        other.setId(9L);
        when(tripService.staffOf("other@test")).thenReturn(other);
        assertThatThrownBy(() -> service.pickedUp("other@test", 1L, 7L, "KG1", 1)).hasMessageContaining("not found");

        stop.setStopStatus(TripStopStatus.COMPLETED);
        assertThatThrownBy(() -> service.pickedUp("me@test", 1L, 7L, "KG1", 1)).hasMessageContaining("already done");
        verifyNoInteractions(orderStatus);
    }
}
