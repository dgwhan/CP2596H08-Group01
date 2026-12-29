package com.example.logistics.trip.service;

import com.example.logistics.entities.Hub;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.Trip;
import com.example.logistics.entities.Vehicle;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.entities.enums.TripStatus;
import com.example.logistics.entities.enums.TripType;
import com.example.logistics.entities.enums.VehicleStatus;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import com.example.logistics.trip.repository.TripRepository;
import com.example.logistics.trip.repository.TripShipmentRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TripServiceTest {

    @Mock
    private TripRepository tripRepository;

    @Mock
    private TripShipmentRepository tripShipmentRepository;

    @Mock
    private ShipmentOrderRepository shipmentOrderRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private DriverRepository driverRepository;

    @Mock
    private DispatcherStaffRepository dispatcherStaffRepository;

    @InjectMocks
    private TripService tripService;

    private StaffProfile dispatcher;
    private StaffProfile driver;
    private StaffProfile delivery;
    private Hub hub;

    @BeforeEach
    void setUp() {
        hub = mock(Hub.class);
        lenient().when(hub.getId()).thenReturn(2L);

        dispatcher = mock(StaffProfile.class);
        lenient().when(dispatcher.getHub()).thenReturn(hub);

        driver = mock(StaffProfile.class);
        lenient().when(driver.getId()).thenReturn(10L);
        lenient().when(driver.getStaffType()).thenReturn(StaffType.DRIVER);
        lenient().when(driver.getHub()).thenReturn(hub);

        delivery = mock(StaffProfile.class);
        lenient().when(delivery.getId()).thenReturn(11L);
        lenient().when(delivery.getStaffType()).thenReturn(StaffType.DELIVERY);
        lenient().when(delivery.getHub()).thenReturn(hub);

        lenient().when(dispatcherStaffRepository.findByLoginEmail("dispatcher@kargo.vn"))
                .thenReturn(Optional.of(dispatcher));

        lenient().when(driverRepository
                .findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                        eq(2L),
                        eq(StaffStatus.ACTIVE),
                        anyList()
                ))
                .thenReturn(List.of(driver, delivery));
    }

    // SCRUM-95: Kiểm tra bằng lái Driver

    @Test
    void shouldRejectDriverWithExpiredLicense() {
        when(driver.getLicenseNo()).thenReturn("DRV-LICENSE-001");
        when(driver.getLicenseClass()).thenReturn("C1");
        when(driver.getLicenseExpiry()).thenReturn(
                LocalDate.of(2026, 12, 28)
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> tripService.createTrip(
                        "dispatcher@kargo.vn",
                        TripType.DELIVERY,
                        LocalDate.of(2026, 12, 29),
                        "MORNING",
                        20L,
                        10L,
                        11L,
                        List.of(1001L),
                        "Test expired license"
                )
        );

        assertEquals(
                "Driver's driving license is missing or expired",
                exception.getMessage()
        );

        verifyNoInteractions(vehicleRepository);
        verifyNoInteractions(shipmentOrderRepository);
    }

    @Test
    void shouldRejectDriverWithMissingLicenseNumber() {
        when(driver.getLicenseNo()).thenReturn(" ");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> tripService.createTrip(
                        "dispatcher@kargo.vn",
                        TripType.DELIVERY,
                        LocalDate.of(2026, 12, 29),
                        "MORNING",
                        20L,
                        10L,
                        11L,
                        List.of(1001L),
                        "Test missing license number"
                )
        );

        assertEquals(
                "Driver does not have a valid driving license number",
                exception.getMessage()
        );

        verifyNoInteractions(vehicleRepository);
        verifyNoInteractions(shipmentOrderRepository);
    }

    @Test
    void shouldRejectDriverWithMissingLicenseClass() {
        when(driver.getLicenseNo()).thenReturn("DRV-LICENSE-001");
        when(driver.getLicenseClass()).thenReturn(" ");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> tripService.createTrip(
                        "dispatcher@kargo.vn",
                        TripType.DELIVERY,
                        LocalDate.of(2026, 12, 29),
                        "MORNING",
                        20L,
                        10L,
                        11L,
                        List.of(1001L),
                        "Test missing license class"
                )
        );

        assertEquals(
                "Driver does not have a driving license class",
                exception.getMessage()
        );

        verifyNoInteractions(vehicleRepository);
        verifyNoInteractions(shipmentOrderRepository);
    }

    @Test
    void shouldRejectDriverWithIncompatibleLicenseClass() {
        LocalDate tripDate = LocalDate.of(2026, 12, 29);

        when(driver.getLicenseNo()).thenReturn("DRV-LICENSE-001");
        when(driver.getLicenseClass()).thenReturn("B");
        when(driver.getLicenseExpiry()).thenReturn(tripDate);

        Vehicle vehicle = mock(Vehicle.class);
        Hub vehicleHub = mock(Hub.class);

        when(vehicleRepository.findWithHubById(20L))
                .thenReturn(Optional.of(vehicle));

        when(vehicle.getHub()).thenReturn(vehicleHub);
        when(vehicleHub.getId()).thenReturn(2L);
        when(vehicle.getStatus()).thenReturn(VehicleStatus.AVAILABLE);
        when(vehicle.getRequiredLicenseClass()).thenReturn("C1");

        when(vehicle.getInspectionExpiry()).thenReturn(
                LocalDate.of(2027, 12, 31)
        );
        when(vehicle.getInsuranceExpiry()).thenReturn(
                LocalDate.of(2027, 12, 31)
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> tripService.createTrip(
                        "dispatcher@kargo.vn",
                        TripType.DELIVERY,
                        tripDate,
                        "MORNING",
                        20L,
                        10L,
                        11L,
                        List.of(1001L),
                        "Test incompatible license class"
                )
        );

        assertEquals(
                "Driver's license class is not suitable for this vehicle",
                exception.getMessage()
        );

        verifyNoInteractions(shipmentOrderRepository);
    }

    // SCRUM-102: Driver và Delivery phản hồi Trip

    private Trip createDraftTrip() {
        Trip trip = new Trip();

        trip.setId(100L);
        trip.setHub(hub);
        trip.setPrimaryStaff(driver);
        trip.setAssistantStaff(delivery);
        trip.setStatus(TripStatus.DRAFT);
        trip.setPrimaryStaffResponse("PENDING");
        trip.setAssistantStaffResponse("PENDING");

        return trip;
    }

    private void mockStaffAndTrip(
            String email,
            StaffProfile staff,
            Trip trip
    ) {
        when(driverRepository.findByUserEmail(email))
                .thenReturn(Optional.of(staff));

        when(tripRepository.findWithDetailsById(100L))
                .thenReturn(Optional.of(trip));

        lenient().when(tripRepository.save(any(Trip.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldAllowDriverToAcceptTrip() {
        Trip trip = createDraftTrip();

        mockStaffAndTrip("driver@kargo.vn", driver, trip);

        tripService.respondToTrip(
                "driver@kargo.vn",
                100L,
                true,
                null
        );

        assertEquals("ACCEPTED", trip.getPrimaryStaffResponse());
        assertEquals("PENDING", trip.getAssistantStaffResponse());
        assertEquals(TripStatus.DRAFT, trip.getStatus());

        verify(tripRepository).save(trip);
    }

    @Test
    void shouldAllowDeliveryToAcceptTrip() {
        Trip trip = createDraftTrip();

        mockStaffAndTrip("delivery@kargo.vn", delivery, trip);

        tripService.respondToTrip(
                "delivery@kargo.vn",
                100L,
                true,
                null
        );

        assertEquals("PENDING", trip.getPrimaryStaffResponse());
        assertEquals("ACCEPTED", trip.getAssistantStaffResponse());
        assertEquals(TripStatus.DRAFT, trip.getStatus());

        verify(tripRepository).save(trip);
    }

    @Test
    void shouldChangeTripToAssignedWhenBothStaffAccept() {
        Trip trip = createDraftTrip();

        mockStaffAndTrip("driver@kargo.vn", driver, trip);
        when(driverRepository.findByUserEmail("delivery@kargo.vn"))
                .thenReturn(Optional.of(delivery));

        tripService.respondToTrip(
                "driver@kargo.vn",
                100L,
                true,
                null
        );

        tripService.respondToTrip(
                "delivery@kargo.vn",
                100L,
                true,
                null
        );

        assertEquals("ACCEPTED", trip.getPrimaryStaffResponse());
        assertEquals("ACCEPTED", trip.getAssistantStaffResponse());
        assertEquals(TripStatus.ASSIGNED, trip.getStatus());

        verify(tripRepository, times(2)).save(trip);
    }

    @Test
    void shouldRejectTripAndSaveReason() {
        Trip trip = createDraftTrip();

        mockStaffAndTrip("driver@kargo.vn", driver, trip);

        tripService.respondToTrip(
                "driver@kargo.vn",
                100L,
                false,
                "  Schedule conflict  "
        );

        assertEquals("REJECTED", trip.getPrimaryStaffResponse());
        assertEquals("Schedule conflict", trip.getPrimaryStaffRejectReason());
        assertEquals("PENDING", trip.getAssistantStaffResponse());
        assertEquals(TripStatus.DRAFT, trip.getStatus());

        verify(tripRepository).save(trip);
    }

    @Test
    void shouldRejectResponseWithoutReason() {
        Trip trip = createDraftTrip();

        mockStaffAndTrip("driver@kargo.vn", driver, trip);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> tripService.respondToTrip(
                        "driver@kargo.vn",
                        100L,
                        false,
                        " "
                )
        );

        assertEquals("Rejection reason is required", exception.getMessage());

        verify(tripRepository, never()).save(any(Trip.class));
    }

    @Test
    void shouldNotAllowUnassignedStaffToRespond() {
        Trip trip = createDraftTrip();

        StaffProfile otherDriver = mock(StaffProfile.class);

        when(otherDriver.getId()).thenReturn(12L);
        when(otherDriver.getHub()).thenReturn(hub);
        when(otherDriver.getStaffType()).thenReturn(StaffType.DRIVER);

        mockStaffAndTrip("other@kargo.vn", otherDriver, trip);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> tripService.respondToTrip(
                        "other@kargo.vn",
                        100L,
                        true,
                        null
                )
        );

        assertEquals("You are not assigned as Driver", exception.getMessage());

        verify(tripRepository, never()).save(any(Trip.class));
    }

    @Test
    void shouldNotAllowStaffToRespondTwice() {
        Trip trip = createDraftTrip();
        trip.setPrimaryStaffResponse("ACCEPTED");

        mockStaffAndTrip("driver@kargo.vn", driver, trip);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> tripService.respondToTrip(
                        "driver@kargo.vn",
                        100L,
                        true,
                        null
                )
        );

        assertEquals(
                "You have already responded to this trip",
                exception.getMessage()
        );

        verify(tripRepository, never()).save(any(Trip.class));
    }

    @Test
    void shouldNotAllowResponseWhenTripIsNotDraft() {
        Trip trip = createDraftTrip();
        trip.setStatus(TripStatus.ASSIGNED);

        mockStaffAndTrip("driver@kargo.vn", driver, trip);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> tripService.respondToTrip(
                        "driver@kargo.vn",
                        100L,
                        true,
                        null
                )
        );

        assertEquals(
                "This trip is no longer waiting for staff responses",
                exception.getMessage()
        );

        verify(tripRepository, never()).save(any(Trip.class));
    }
}