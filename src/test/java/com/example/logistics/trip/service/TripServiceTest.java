package com.example.logistics.trip.service;

import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.Trip;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.OrderChangeRequest;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.order.repository.OrderChangeRequestRepository;
import com.example.logistics.entities.enums.TripStatus;
import com.example.logistics.pricing.repository.NetworkVersionRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.repository.TripRepository;
import com.example.logistics.trip.repository.TripShipmentRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.List;
import java.util.Map;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class TripServiceTest {
    private final TripRepository trips = mock(TripRepository.class);
    private final DriverRepository staff = mock(DriverRepository.class);
    private final OrderChangeRequestRepository changes = mock(OrderChangeRequestRepository.class);
    private final TripService service = new TripService(trips, mock(TripShipmentRepository.class),
            mock(ShipmentOrderRepository.class), staff, mock(NetworkVersionRepository.class), changes);

    @Test
    void redeliveryCannotBeScheduledBeforeSenderRequestedDate() {
        ShipmentOrder order = new ShipmentOrder();
        order.setId(5L);
        order.setWaybillNo("KG1");
        order.setStatus(OrderStatus.DELIVERY_FAILED);
        OrderChangeRequest request = new OrderChangeRequest();
        request.setOrder(order);
        request.setChangeDetail(Map.of("from", "15/03/2027"));
        when(changes.redeliveries(List.of(5L))).thenReturn(List.of(request));

        assertThatThrownBy(() -> service.checkRedeliveryDate(List.of(order), LocalDate.of(2027, 3, 14)))
                .hasMessageContaining("KG1");
        service.checkRedeliveryDate(List.of(order), LocalDate.of(2027, 3, 15));
    }

    @Test
    void bothResponsesAssignTheTrip() {
        StaffProfile driver = new StaffProfile();
        driver.setId(1L);
        StaffProfile delivery = new StaffProfile();
        delivery.setId(2L);
        Trip trip = new Trip();
        trip.setPrimaryStaff(driver);
        trip.setAssistantStaff(delivery);
        trip.setStatus(TripStatus.DRAFT);
        when(staff.findByUserEmail("driver")).thenReturn(Optional.of(driver));
        when(staff.findByUserEmail("delivery")).thenReturn(Optional.of(delivery));
        when(trips.lockById(3L)).thenReturn(Optional.of(trip));

        service.respond("driver", 3L, true, null);
        assertThat(trip.getStatus()).isEqualTo(TripStatus.DRAFT);
        service.respond("delivery", 3L, true, null);
        assertThat(trip.getStatus()).isEqualTo(TripStatus.ASSIGNED);
    }

    @Test
    void rejectionRequiresReasonAndKeepsTripInDraft() {
        StaffProfile driver = new StaffProfile();
        driver.setId(1L);
        Trip trip = new Trip();
        trip.setPrimaryStaff(driver);
        trip.setStatus(TripStatus.DRAFT);
        when(staff.findByUserEmail("driver")).thenReturn(Optional.of(driver));
        when(trips.lockById(3L)).thenReturn(Optional.of(trip));
        assertThatThrownBy(() -> service.respond("driver", 3L, false, " "))
                .isInstanceOf(IllegalArgumentException.class);
        service.respond("driver", 3L, false, "Unavailable");
        assertThat(trip.getPrimaryStaffResponse()).isEqualTo("REJECTED");
        assertThat(trip.getPrimaryStaffRejectReason()).isEqualTo("Unavailable");
        assertThat(trip.getStatus()).isEqualTo(TripStatus.DRAFT);
    }
}
