package com.example.logistics.trip.service;

import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import com.example.logistics.trip.repository.TripRepository;
import com.example.logistics.trip.repository.TripShipmentRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TripService {

    private static final String PENDING = "PENDING";
    private static final String ACCEPTED = "ACCEPTED";
    private static final String REJECTED = "REJECTED";

    private final TripRepository tripRepository;
    private final TripShipmentRepository tripShipmentRepository;
    private final ShipmentOrderRepository shipmentOrderRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverRepository driverRepository;
    private final DispatcherStaffRepository dispatcherStaffRepository;

    @Transactional
    public Trip createTrip(
            String dispatcherEmail,
            TripType tripType,
            LocalDate tripDate,
            String shiftCode,
            Long vehicleId,
            Long driverId,
            Long deliveryId,
            List<Long> orderIds,
            String note
    ) {
        StaffProfile dispatcher = dispatcherStaffRepository
                .findByLoginEmail(dispatcherEmail)
                .orElseThrow(() -> new IllegalArgumentException("Dispatcher not found"));

        Hub hub = dispatcher.getHub();

        if (hub == null) {
            throw new IllegalArgumentException("Dispatcher has no assigned hub");
        }

        Long hubId = hub.getId();

        if (tripType == null || tripDate == null) {
            throw new IllegalArgumentException("Trip type and trip date are required");
        }

        if (shiftCode == null || shiftCode.isBlank()) {
            throw new IllegalArgumentException("Trip shift is required");
        }

        if (orderIds == null || orderIds.isEmpty()) {
            throw new IllegalArgumentException("Please select at least one order");
        }

        if (new HashSet<>(orderIds).size() != orderIds.size()) {
            throw new IllegalArgumentException("Duplicate orders are not allowed");
        }

        List<StaffProfile> availableStaff =
                driverRepository.findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                        hubId,
                        StaffStatus.ACTIVE,
                        List.of(StaffType.DRIVER, StaffType.DELIVERY)
                );

        StaffProfile driver = availableStaff.stream()
                .filter(s -> Objects.equals(s.getId(), driverId))
                .filter(s -> s.getStaffType() == StaffType.DRIVER)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Driver is invalid or unavailable"
                ));

        StaffProfile delivery = availableStaff.stream()
                .filter(s -> Objects.equals(s.getId(), deliveryId))
                .filter(s -> s.getStaffType() == StaffType.DELIVERY)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Delivery is invalid or unavailable"
                ));

        if (Objects.equals(driverId, deliveryId)) {
            throw new IllegalArgumentException("Driver and Delivery must be different");
        }

        validateDriverLicense(driver, tripDate);

        Vehicle vehicle = vehicleRepository.findWithHubById(vehicleId)
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found"));

        validateVehicle(vehicle, hubId, tripDate);

        if (!isLicenseClassCompatible(
                driver.getLicenseClass(),
                vehicle.getRequiredLicenseClass()
        )) {
            throw new IllegalArgumentException(
                    "Driver's license class is not suitable for this vehicle"
            );
        }

        List<TripStatus> activeStatuses = List.of(
                TripStatus.DRAFT,
                TripStatus.ASSIGNED,
                TripStatus.IN_PROGRESS
        );

        if (hasDriverScheduleConflict(tripDate, shiftCode, driverId, activeStatuses)) {
            throw new IllegalArgumentException(
                    "This Driver is already assigned to another trip in this shift"
            );
        }

        if (hasDeliveryScheduleConflict(tripDate, shiftCode, deliveryId, activeStatuses)) {
            throw new IllegalArgumentException(
                    "This Delivery is already assigned to another trip in this shift"
            );
        }

        if (hasVehicleScheduleConflict(tripDate, shiftCode, vehicleId, activeStatuses)) {
            throw new IllegalArgumentException(
                    "This Vehicle is already assigned to another trip in this shift"
            );
        }

        List<ShipmentOrder> availableOrders =
                shipmentOrderRepository.findAvailableForTripByHub(hubId);

        Map<Long, ShipmentOrder> availableOrderMap = new HashMap<>();

        for (ShipmentOrder order : availableOrders) {
            availableOrderMap.put(order.getId(), order);
        }

        List<ShipmentOrder> selectedOrders = new ArrayList<>();
        BigDecimal totalWeight = BigDecimal.ZERO;

        for (Long orderId : orderIds) {
            ShipmentOrder order = availableOrderMap.get(orderId);

            if (order == null) {
                throw new IllegalArgumentException(
                        "Order " + orderId + " is unavailable or already assigned"
                );
            }

            selectedOrders.add(order);

            if (order.getActualWeightKg() != null) {
                totalWeight = totalWeight.add(order.getActualWeightKg());
            }
        }

        if (vehicle.getPayloadKg() == null
                || vehicle.getPayloadKg().compareTo(totalWeight) < 0) {
            throw new IllegalArgumentException(
                    "Vehicle payload is insufficient for selected orders"
            );
        }

        // Trip chờ Driver và Delivery xác nhận
        Trip trip = new Trip();
        trip.setHub(hub);
        trip.setVehicle(vehicle);
        trip.setPrimaryStaff(driver);
        trip.setAssistantStaff(delivery);
        trip.setTripCode(generateTripCode(tripDate));
        trip.setTripType(tripType);
        trip.setTripDate(tripDate);
        trip.setShiftCode(shiftCode);
        trip.setStatus(TripStatus.DRAFT);
        trip.setPrimaryStaffResponse(PENDING);
        trip.setAssistantStaffResponse(PENDING);
        trip.setPrimaryStaffRejectReason(null);
        trip.setAssistantStaffRejectReason(null);
        trip.setNote(note);

        trip = tripRepository.save(trip);

        List<TripShipment> tripShipments = new ArrayList<>();

        for (int i = 0; i < selectedOrders.size(); i++) {
            TripShipment tripShipment = new TripShipment();
            tripShipment.setTrip(trip);
            tripShipment.setOrder(selectedOrders.get(i));
            tripShipment.setStopSeq((short) (i + 1));
            tripShipment.setStopStatus(TripStopStatus.PENDING);

            tripShipments.add(tripShipment);
        }

        tripShipmentRepository.saveAll(tripShipments);

        return trip;
    }

    // Nhân viên xem các Trip được phân công
    @Transactional(readOnly = true)
    public List<Trip> getMyTrips(String staffEmail) {
        StaffProfile staff = driverRepository.findByUserEmail(staffEmail)
                .orElseThrow(() -> new IllegalArgumentException("Staff not found"));

        return tripRepository
                .findByPrimaryStaff_IdOrAssistantStaff_IdOrderByTripDateDescIdDesc(
                        staff.getId(),
                        staff.getId()
                );
    }

    // Driver hoặc Delivery phản hồi Trip
    @Transactional
    public Trip respondToTrip(
            String staffEmail,
            Long tripId,
            boolean accepted,
            String rejectReason
    ) {
        StaffProfile staff = driverRepository.findByUserEmail(staffEmail)
                .orElseThrow(() -> new IllegalArgumentException("Staff not found"));

        Trip trip = tripRepository.findWithDetailsById(tripId)
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));

        if (trip.getHub() == null
                || staff.getHub() == null
                || !Objects.equals(staff.getHub().getId(), trip.getHub().getId())) {
            throw new IllegalArgumentException("Trip not found");
        }

        if (trip.getStatus() != TripStatus.DRAFT) {
            throw new IllegalArgumentException(
                    "This trip is no longer waiting for staff responses"
            );
        }

        if (!accepted && (rejectReason == null || rejectReason.isBlank())) {
            throw new IllegalArgumentException("Rejection reason is required");
        }

        if (staff.getStaffType() == StaffType.DRIVER) {

            if (trip.getPrimaryStaff() == null
                    || !Objects.equals(trip.getPrimaryStaff().getId(), staff.getId())) {
                throw new IllegalArgumentException("You are not assigned as Driver");
            }

            if (!PENDING.equals(trip.getPrimaryStaffResponse())) {
                throw new IllegalArgumentException("You have already responded to this trip");
            }

            trip.setPrimaryStaffResponse(accepted ? ACCEPTED : REJECTED);
            trip.setPrimaryStaffRejectReason(accepted ? null : rejectReason.trim());

        } else if (staff.getStaffType() == StaffType.DELIVERY) {

            if (trip.getAssistantStaff() == null
                    || !Objects.equals(trip.getAssistantStaff().getId(), staff.getId())) {
                throw new IllegalArgumentException("You are not assigned as Delivery");
            }

            if (!PENDING.equals(trip.getAssistantStaffResponse())) {
                throw new IllegalArgumentException("You have already responded to this trip");
            }

            trip.setAssistantStaffResponse(accepted ? ACCEPTED : REJECTED);
            trip.setAssistantStaffRejectReason(accepted ? null : rejectReason.trim());

        } else {
            throw new IllegalArgumentException(
                    "You are not allowed to respond to this trip"
            );
        }

        if (ACCEPTED.equals(trip.getPrimaryStaffResponse())
                && ACCEPTED.equals(trip.getAssistantStaffResponse())) {
            trip.setStatus(TripStatus.ASSIGNED);
        } else {
            trip.setStatus(TripStatus.DRAFT);
        }

        return tripRepository.save(trip);
    }

    // Dispatcher phân công lại nhân viên cho Trip
    @Transactional
    public Trip reassignTripStaff(
            String dispatcherEmail,
            Long tripId,
            Long driverId,
            Long deliveryId
    ) {
        StaffProfile dispatcher = dispatcherStaffRepository
                .findByLoginEmail(dispatcherEmail)
                .orElseThrow(() -> new IllegalArgumentException("Dispatcher not found"));

        Trip trip = tripRepository.findWithDetailsById(tripId)
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));

        if (dispatcher.getHub() == null
                || trip.getHub() == null
                || !Objects.equals(
                        dispatcher.getHub().getId(),
                        trip.getHub().getId()
                )) {
            throw new IllegalArgumentException("Trip not found");
        }

        if (trip.getStatus() != TripStatus.DRAFT) {
            throw new IllegalArgumentException("Only draft trips can be reassigned");
        }

        List<StaffProfile> availableStaff =
                driverRepository.findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                        dispatcher.getHub().getId(),
                        StaffStatus.ACTIVE,
                        List.of(StaffType.DRIVER, StaffType.DELIVERY)
                );

        StaffProfile driver = availableStaff.stream()
                .filter(s -> Objects.equals(s.getId(), driverId))
                .filter(s -> s.getStaffType() == StaffType.DRIVER)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Driver is invalid"));

        StaffProfile delivery = availableStaff.stream()
                .filter(s -> Objects.equals(s.getId(), deliveryId))
                .filter(s -> s.getStaffType() == StaffType.DELIVERY)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Delivery is invalid"));

        if (Objects.equals(driverId, deliveryId)) {
            throw new IllegalArgumentException("Driver and Delivery must be different");
        }

        validateDriverLicense(driver, trip.getTripDate());

        Vehicle vehicle = trip.getVehicle();

        if (vehicle == null) {
            throw new IllegalArgumentException("Trip has no assigned vehicle");
        }

        validateVehicle(vehicle, dispatcher.getHub().getId(), trip.getTripDate());

        if (!isLicenseClassCompatible(
                driver.getLicenseClass(),
                vehicle.getRequiredLicenseClass()
        )) {
            throw new IllegalArgumentException(
                    "Driver's license class is not suitable for this vehicle"
            );
        }

        List<TripStatus> activeStatuses = List.of(
                TripStatus.DRAFT,
                TripStatus.ASSIGNED,
                TripStatus.IN_PROGRESS
        );

        // Kiểm tra lịch của Driver mới
        if (!Objects.equals(trip.getPrimaryStaff().getId(), driverId)
                && hasDriverScheduleConflict(
                        trip.getTripDate(), trip.getShiftCode(), driverId, activeStatuses
                )) {
            throw new IllegalArgumentException(
                    "This Driver is already assigned to another trip in this shift"
            );
        }

        // Kiểm tra lịch của Delivery mới
        if (!Objects.equals(trip.getAssistantStaff().getId(), deliveryId)
                && hasDeliveryScheduleConflict(
                        trip.getTripDate(), trip.getShiftCode(), deliveryId, activeStatuses
                )) {
            throw new IllegalArgumentException(
                    "This Delivery is already assigned to another trip in this shift"
            );
        }

        // Kiểm tra Vehicle không bị trùng với Trip khác
        boolean vehicleConflict = tripRepository
                .findByHub_IdOrderByTripDateDescIdDesc(dispatcher.getHub().getId())
                .stream()
                .anyMatch(other ->
                        !Objects.equals(other.getId(), tripId)
                                && Objects.equals(other.getTripDate(), trip.getTripDate())
                                && Objects.equals(other.getShiftCode(), trip.getShiftCode())
                                && other.getVehicle() != null
                                && Objects.equals(
                                        other.getVehicle().getId(),
                                        vehicle.getId()
                                )
                                && activeStatuses.contains(other.getStatus())
                                && !REJECTED.equals(other.getPrimaryStaffResponse())
                                && !REJECTED.equals(other.getAssistantStaffResponse())
                );

        if (vehicleConflict) {
            throw new IllegalArgumentException(
                    "This Vehicle is already assigned to another trip in this shift"
            );
        }

        // Chỉ reset phản hồi của nhân viên được thay thế
        if (!Objects.equals(trip.getPrimaryStaff().getId(), driverId)) {
            trip.setPrimaryStaff(driver);
            trip.setPrimaryStaffResponse(PENDING);
            trip.setPrimaryStaffRejectReason(null);
        }

        if (!Objects.equals(trip.getAssistantStaff().getId(), deliveryId)) {
            trip.setAssistantStaff(delivery);
            trip.setAssistantStaffResponse(PENDING);
            trip.setAssistantStaffRejectReason(null);
        }

        if (ACCEPTED.equals(trip.getPrimaryStaffResponse())
                && ACCEPTED.equals(trip.getAssistantStaffResponse())) {
            trip.setStatus(TripStatus.ASSIGNED);
        } else {
            trip.setStatus(TripStatus.DRAFT);
        }

        return tripRepository.save(trip);
    }

    @Transactional(readOnly = true)
    public List<Trip> getTripsByHub(Long hubId) {
        return tripRepository.findByHub_IdOrderByTripDateDescIdDesc(hubId);
    }

    @Transactional(readOnly = true)
    public Trip getTripDetail(Long tripId, Long hubId) {
        Trip trip = tripRepository.findWithDetailsById(tripId)
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));

        if (trip.getHub() == null
                || !Objects.equals(trip.getHub().getId(), hubId)) {
            throw new IllegalArgumentException("Trip not found");
        }

        return trip;
    }

    @Transactional(readOnly = true)
    public List<TripShipment> getTripShipments(Long tripId) {
        return tripShipmentRepository.findByTrip_IdOrderByStopSeqAsc(tripId);
    }

    private void validateDriverLicense(StaffProfile driver, LocalDate tripDate) {
        if (driver.getLicenseNo() == null || driver.getLicenseNo().isBlank()) {
            throw new IllegalArgumentException(
                    "Driver does not have a valid driving license number"
            );
        }

        if (driver.getLicenseClass() == null || driver.getLicenseClass().isBlank()) {
            throw new IllegalArgumentException(
                    "Driver does not have a driving license class"
            );
        }

        if (driver.getLicenseExpiry() == null
                || driver.getLicenseExpiry().isBefore(tripDate)) {
            throw new IllegalArgumentException(
                    "Driver's driving license is missing or expired"
            );
        }
    }

    private void validateVehicle(
            Vehicle vehicle,
            Long hubId,
            LocalDate tripDate
    ) {
        if (vehicle.getHub() == null
                || !Objects.equals(vehicle.getHub().getId(), hubId)) {
            throw new IllegalArgumentException("Vehicle does not belong to your hub");
        }

        if (vehicle.getStatus() != VehicleStatus.AVAILABLE) {
            throw new IllegalArgumentException("Vehicle is not available");
        }

        if (vehicle.getInspectionExpiry() == null
                || vehicle.getInspectionExpiry().isBefore(tripDate)) {
            throw new IllegalArgumentException(
                    "Vehicle inspection document is missing or expired"
            );
        }

        if (vehicle.getInsuranceExpiry() == null
                || vehicle.getInsuranceExpiry().isBefore(tripDate)) {
            throw new IllegalArgumentException(
                    "Vehicle insurance document is missing or expired"
            );
        }
    }

    private boolean hasDriverScheduleConflict(
            LocalDate date,
            String shift,
            Long staffId,
            Collection<TripStatus> statuses
    ) {
        return tripRepository
                .existsByTripDateAndShiftCodeAndPrimaryStaff_IdAndStatusInAndPrimaryStaffResponseNot(
                        date, shift, staffId, statuses, REJECTED
                );
    }

    private boolean hasDeliveryScheduleConflict(
            LocalDate date,
            String shift,
            Long staffId,
            Collection<TripStatus> statuses
    ) {
        return tripRepository
                .existsByTripDateAndShiftCodeAndAssistantStaff_IdAndStatusInAndAssistantStaffResponseNot(
                        date, shift, staffId, statuses, REJECTED
                );
    }

    private boolean hasVehicleScheduleConflict(
            LocalDate date,
            String shift,
            Long vehicleId,
            Collection<TripStatus> statuses
    ) {
        return tripRepository
                .existsByTripDateAndShiftCodeAndVehicle_IdAndStatusInAndPrimaryStaffResponseNotAndAssistantStaffResponseNot(
                        date, shift, vehicleId, statuses, REJECTED, REJECTED
                );
    }

    private boolean isLicenseClassCompatible(
            String driverLicenseClass,
            String requiredLicenseClass
    ) {
        if (driverLicenseClass == null || requiredLicenseClass == null) {
            return false;
        }

        Map<String, Set<String>> compatibleClasses = Map.of(
                "B", Set.of("B", "C1", "C", "D1", "D2", "D"),
                "C1", Set.of("C1", "C", "D1", "D2", "D"),
                "C", Set.of("C", "D1", "D2", "D")
        );

        Set<String> acceptedClasses = compatibleClasses.get(
                requiredLicenseClass.trim().toUpperCase()
        );

        return acceptedClasses != null
                && acceptedClasses.contains(
                        driverLicenseClass.trim().toUpperCase()
                );
    }

    private String generateTripCode(LocalDate tripDate) {
        String datePart = tripDate.format(DateTimeFormatter.BASIC_ISO_DATE);
        String tripCode;

        do {
            String randomPart = UUID.randomUUID()
                    .toString()
                    .substring(0, 8)
                    .toUpperCase();

            tripCode = "TR-" + datePart + "-" + randomPart;

        } while (tripRepository.existsByTripCode(tripCode));

        return tripCode;
    }
}
