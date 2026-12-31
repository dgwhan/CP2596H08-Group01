package com.example.logistics.trip.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import com.example.logistics.pricing.repository.NetworkVersionRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.repository.TripRepository;
import com.example.logistics.trip.repository.TripShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class TripService {

    public static final List<String> SHIFTS = List.of("MORNING", "AFTERNOON", "NIGHT");
    private static final List<StaffType> CREW = List.of(StaffType.DRIVER, StaffType.DELIVERY);

    private static final String PENDING = "PENDING";
    private static final String ACCEPTED = "ACCEPTED";
    private static final String REJECTED = "REJECTED";

    private final TripRepository trips;
    private final TripShipmentRepository stops;
    private final ShipmentOrderRepository orders;
    private final DriverRepository staff;
    private final VehicleRepository vehicleRepository;
    private final DispatcherStaffRepository dispatcherStaffRepository;
    private final NetworkVersionRepository networks;

    public StaffProfile staffOf(String email) {
        return staff.findByUserEmail(email)
                .orElseThrow(() -> new IllegalStateException("No staff profile is linked to this account."));
    }

    public List<StaffProfile> crew(Long hubId) {
        return staff.findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                hubId, StaffStatus.ACTIVE, CREW);
    }

    @Transactional(readOnly = true)
    public List<ShipmentOrder> pool(TripType type, Long hubId) {
        Long networkId = networks.findFirstByStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromDescVersionNoDesc(
                NetworkStatus.PUBLISHED, LocalDate.now())
                .map(NetworkVersion::getId)
                .orElse(null);

        if (networkId == null) return List.of();

        return switch (type) {
            case PICKUP -> orders.awaitingPickup(OrderStatus.CONFIRMED, hubId, networkId);
            case DELIVERY -> orders.awaitingDelivery(
                    EnumSet.of(OrderStatus.IN_TRANSIT, OrderStatus.DELIVERY_FAILED, OrderStatus.RETURNING),
                    hubId, networkId);
            case LINEHAUL -> throw new IllegalArgumentException("Linehaul trips are not supported yet.");
        };
    }

    // Luồng tạo Trip hiện tại của HEAD
    @Transactional
    public Long create(String email, TripType type, LocalDate date, String shift,
                       Long staffId, Long assistantId, Long vehicleId, List<String> waybills) {

        Hub hub = staffOf(email).getHub();

        if (date.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("The trip date cannot be in the past.");
        }
        if (!SHIFTS.contains(shift)) {
            throw new IllegalArgumentException("Choose a valid shift.");
        }
        if (waybills == null || waybills.isEmpty()) {
            throw new IllegalArgumentException("Choose at least one order.");
        }
        if (staffId.equals(assistantId)) {
            throw new IllegalArgumentException("The assistant must be another person.");
        }

        List<Long> crewIds = Stream.of(staffId, assistantId)
                .filter(Objects::nonNull)
                .sorted()
                .toList();

        List<StaffProfile> crew = trips.lockStaff(crewIds);

        if (crew.size() != crewIds.size()) {
            throw new IllegalArgumentException("Choose valid staff.");
        }

        crew.forEach(s -> checkStaff(s, hub, date));

        Vehicle vehicle = trips.lockVehicle(vehicleId)
                .orElseThrow(() -> new IllegalArgumentException("Choose a valid vehicle."));

        checkVehicle(vehicle, hub, date);

        if (trips.isStaffBusy(crewIds, date, shift)) {
            throw new IllegalStateException("This staff member already has a trip in that shift.");
        }

        if (trips.isVehicleBusy(vehicleId, date, shift)) {
            throw new IllegalStateException("This vehicle already has a trip in that shift.");
        }

        Set<String> wanted = new TreeSet<>(waybills);
        wanted.forEach(orders::lockByWaybillNo);

        List<ShipmentOrder> chosen = pool(type, hub.getId()).stream()
                .filter(o -> wanted.contains(o.getWaybillNo()))
                .sorted(route(type))
                .toList();

        if (chosen.size() != wanted.size()) {
            throw new IllegalStateException(
                    "Some orders are no longer available. Reload the page and choose again.");
        }

        BigDecimal weight = chosen.stream()
                .map(ShipmentOrder::getActualWeightKg)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (weight.compareTo(vehicle.getPayloadKg()) > 0) {
            throw new IllegalArgumentException("The orders weigh "
                    + weight.stripTrailingZeros().toPlainString()
                    + " kg, over the vehicle payload of "
                    + vehicle.getPayloadKg().stripTrailingZeros().toPlainString() + " kg.");
        }

        StaffProfile primary = crew.stream()
                .filter(s -> s.getId().equals(staffId))
                .findFirst()
                .orElseThrow();

        if (primary.getStaffType() == StaffType.DELIVERY
                && primary.getDailyCapacity() != null
                && stops.countOfDay(staffId, date) + chosen.size() > primary.getDailyCapacity()) {
            throw new IllegalArgumentException("This exceeds the daily capacity of "
                    + primary.getDailyCapacity() + " orders for " + primary.getFullName() + ".");
        }

        Trip trip = new Trip();
        trip.setHub(hub);
        trip.setTripType(type);
        trip.setTripDate(date);
        trip.setShiftCode(shift);
        trip.setPrimaryStaff(primary);
        trip.setAssistantStaff(crew.stream()
                .filter(s -> s != primary)
                .findFirst()
                .orElse(null));
        trip.setVehicle(vehicle);
        trip.setStatus(TripStatus.ASSIGNED);

        trips.save(trip);
        trip.setTripCode("TRP-" + trip.getId());

        short seq = 1;
        for (ShipmentOrder order : chosen) {
            TripShipment stop = new TripShipment();
            stop.setTrip(trip);
            stop.setOrder(order);
            stop.setStopSeq(seq++);
            stop.setStopStatus(TripStopStatus.PENDING);
            stops.save(stop);
        }

        return trip.getId();
    }

    // SCRUM-95, SCRUM-102: Luồng tạo Trip có phản hồi Driver và Delivery
    @Transactional
    public Trip createTrip(String dispatcherEmail, TripType tripType, LocalDate tripDate,
                           String shiftCode, Long vehicleId, Long driverId, Long deliveryId,
                           List<Long> orderIds, String note) {

        StaffProfile dispatcher = dispatcherStaffRepository.findByLoginEmail(dispatcherEmail)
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
                staff.findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                        hubId, StaffStatus.ACTIVE, CREW);

        StaffProfile driver = availableStaff.stream()
                .filter(s -> Objects.equals(s.getId(), driverId))
                .filter(s -> s.getStaffType() == StaffType.DRIVER)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Driver is invalid or unavailable"));

        StaffProfile delivery = availableStaff.stream()
                .filter(s -> Objects.equals(s.getId(), deliveryId))
                .filter(s -> s.getStaffType() == StaffType.DELIVERY)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Delivery is invalid or unavailable"));

        if (Objects.equals(driverId, deliveryId)) {
            throw new IllegalArgumentException("Driver and Delivery must be different");
        }

        validateDriverLicense(driver, tripDate);

        Vehicle vehicle = vehicleRepository.findWithHubById(vehicleId)
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found"));

        validateVehicle(vehicle, hubId, tripDate);

        if (!isLicenseClassCompatible(driver.getLicenseClass(), vehicle.getRequiredLicenseClass())) {
            throw new IllegalArgumentException(
                    "Driver's license class is not suitable for this vehicle");
        }

        List<TripStatus> activeStatuses = List.of(
                TripStatus.DRAFT, TripStatus.ASSIGNED, TripStatus.IN_PROGRESS);

        if (hasDriverScheduleConflict(tripDate, shiftCode, driverId, activeStatuses)) {
            throw new IllegalArgumentException(
                    "This Driver is already assigned to another trip in this shift");
        }

        if (hasDeliveryScheduleConflict(tripDate, shiftCode, deliveryId, activeStatuses)) {
            throw new IllegalArgumentException(
                    "This Delivery is already assigned to another trip in this shift");
        }

        if (hasVehicleScheduleConflict(tripDate, shiftCode, vehicleId, activeStatuses)) {
            throw new IllegalArgumentException(
                    "This Vehicle is already assigned to another trip in this shift");
        }

        List<ShipmentOrder> availableOrders = orders.findAvailableForTripByHub(hubId);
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
                        "Order " + orderId + " is unavailable or already assigned");
            }

            selectedOrders.add(order);

            if (order.getActualWeightKg() != null) {
                totalWeight = totalWeight.add(order.getActualWeightKg());
            }
        }

        if (vehicle.getPayloadKg() == null
                || vehicle.getPayloadKg().compareTo(totalWeight) < 0) {
            throw new IllegalArgumentException(
                    "Vehicle payload is insufficient for selected orders");
        }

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

        trip = trips.save(trip);

        List<TripShipment> tripShipments = new ArrayList<>();

        for (int i = 0; i < selectedOrders.size(); i++) {
            TripShipment tripShipment = new TripShipment();
            tripShipment.setTrip(trip);
            tripShipment.setOrder(selectedOrders.get(i));
            tripShipment.setStopSeq((short) (i + 1));
            tripShipment.setStopStatus(TripStopStatus.PENDING);
            tripShipments.add(tripShipment);
        }

        stops.saveAll(tripShipments);

        return trip;
    }

    @Transactional(readOnly = true)
    public List<Trip> getMyTrips(String staffEmail) {
        StaffProfile employee = staff.findByUserEmail(staffEmail)
                .orElseThrow(() -> new IllegalArgumentException("Staff not found"));

        return trips.findByPrimaryStaff_IdOrAssistantStaff_IdOrderByTripDateDescIdDesc(
                employee.getId(), employee.getId());
    }

    @Transactional
    public Trip respondToTrip(String staffEmail, Long tripId, boolean accepted, String rejectReason) {
        StaffProfile employee = staff.findByUserEmail(staffEmail)
                .orElseThrow(() -> new IllegalArgumentException("Staff not found"));

        Trip trip = trips.findWithDetailsById(tripId)
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));

        if (trip.getHub() == null || employee.getHub() == null
                || !Objects.equals(employee.getHub().getId(), trip.getHub().getId())) {
            throw new IllegalArgumentException("Trip not found");
        }

        if (trip.getStatus() != TripStatus.DRAFT) {
            throw new IllegalArgumentException(
                    "This trip is no longer waiting for staff responses");
        }

        if (!accepted && (rejectReason == null || rejectReason.isBlank())) {
            throw new IllegalArgumentException("Rejection reason is required");
        }

        if (employee.getStaffType() == StaffType.DRIVER) {
            if (trip.getPrimaryStaff() == null
                    || !Objects.equals(trip.getPrimaryStaff().getId(), employee.getId())) {
                throw new IllegalArgumentException("You are not assigned as Driver");
            }
            if (!PENDING.equals(trip.getPrimaryStaffResponse())) {
                throw new IllegalArgumentException("You have already responded to this trip");
            }

            trip.setPrimaryStaffResponse(accepted ? ACCEPTED : REJECTED);
            trip.setPrimaryStaffRejectReason(accepted ? null : rejectReason.trim());

        } else if (employee.getStaffType() == StaffType.DELIVERY) {
            if (trip.getAssistantStaff() == null
                    || !Objects.equals(trip.getAssistantStaff().getId(), employee.getId())) {
                throw new IllegalArgumentException("You are not assigned as Delivery");
            }
            if (!PENDING.equals(trip.getAssistantStaffResponse())) {
                throw new IllegalArgumentException("You have already responded to this trip");
            }

            trip.setAssistantStaffResponse(accepted ? ACCEPTED : REJECTED);
            trip.setAssistantStaffRejectReason(accepted ? null : rejectReason.trim());

        } else {
            throw new IllegalArgumentException("You are not allowed to respond to this trip");
        }

        if (ACCEPTED.equals(trip.getPrimaryStaffResponse())
                && ACCEPTED.equals(trip.getAssistantStaffResponse())) {
            trip.setStatus(TripStatus.ASSIGNED);
        } else {
            trip.setStatus(TripStatus.DRAFT);
        }

        return trips.save(trip);
    }

    @Transactional
    public Trip reassignTripStaff(String dispatcherEmail, Long tripId,
                                  Long driverId, Long deliveryId) {

        StaffProfile dispatcher = dispatcherStaffRepository.findByLoginEmail(dispatcherEmail)
                .orElseThrow(() -> new IllegalArgumentException("Dispatcher not found"));

        Trip trip = trips.findWithDetailsById(tripId)
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));

        if (dispatcher.getHub() == null || trip.getHub() == null
                || !Objects.equals(dispatcher.getHub().getId(), trip.getHub().getId())) {
            throw new IllegalArgumentException("Trip not found");
        }

        if (trip.getStatus() != TripStatus.DRAFT) {
            throw new IllegalArgumentException("Only draft trips can be reassigned");
        }

        List<StaffProfile> availableStaff =
                staff.findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                        dispatcher.getHub().getId(), StaffStatus.ACTIVE, CREW);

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

        if (!isLicenseClassCompatible(driver.getLicenseClass(), vehicle.getRequiredLicenseClass())) {
            throw new IllegalArgumentException(
                    "Driver's license class is not suitable for this vehicle");
        }

        List<TripStatus> activeStatuses = List.of(
                TripStatus.DRAFT, TripStatus.ASSIGNED, TripStatus.IN_PROGRESS);

        if (!Objects.equals(trip.getPrimaryStaff().getId(), driverId)
                && hasDriverScheduleConflict(
                        trip.getTripDate(), trip.getShiftCode(), driverId, activeStatuses)) {
            throw new IllegalArgumentException(
                    "This Driver is already assigned to another trip in this shift");
        }

        if (!Objects.equals(trip.getAssistantStaff().getId(), deliveryId)
                && hasDeliveryScheduleConflict(
                        trip.getTripDate(), trip.getShiftCode(), deliveryId, activeStatuses)) {
            throw new IllegalArgumentException(
                    "This Delivery is already assigned to another trip in this shift");
        }

        boolean vehicleConflict = trips
                .findByHub_IdOrderByTripDateDescIdDesc(dispatcher.getHub().getId())
                .stream()
                .anyMatch(other ->
                        !Objects.equals(other.getId(), tripId)
                                && Objects.equals(other.getTripDate(), trip.getTripDate())
                                && Objects.equals(other.getShiftCode(), trip.getShiftCode())
                                && other.getVehicle() != null
                                && Objects.equals(other.getVehicle().getId(), vehicle.getId())
                                && activeStatuses.contains(other.getStatus())
                                && !REJECTED.equals(other.getPrimaryStaffResponse())
                                && !REJECTED.equals(other.getAssistantStaffResponse()));

        if (vehicleConflict) {
            throw new IllegalArgumentException(
                    "This Vehicle is already assigned to another trip in this shift");
        }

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

        return trips.save(trip);
    }

    @Transactional(readOnly = true)
    public List<Trip> getTripsByHub(Long hubId) {
        return trips.findByHub_IdOrderByTripDateDescIdDesc(hubId);
    }

    @Transactional(readOnly = true)
    public Trip getTripDetail(Long tripId, Long hubId) {
        Trip trip = trips.findWithDetailsById(tripId)
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));

        if (trip.getHub() == null || !Objects.equals(trip.getHub().getId(), hubId)) {
            throw new IllegalArgumentException("Trip not found");
        }

        return trip;
    }

    @Transactional(readOnly = true)
    public List<TripShipment> getTripShipments(Long tripId) {
        return stops.findByTrip_IdOrderByStopSeqAsc(tripId);
    }

    // Chỉ hủy chuyến chưa chạy
    @Transactional
    public void cancel(String email, Long tripId, String reason) {
        Long hubId = staffOf(email).getHub().getId();

        Trip trip = trips.lockById(tripId)
                .filter(t -> t.getHub().getId().equals(hubId))
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));

        if (trip.getStatus() != TripStatus.ASSIGNED) {
            throw new IllegalStateException(
                    "Only a trip that has not started can be cancelled.");
        }

        trip.setNote(Forms.required(reason, 255, "Reason"));
        trip.setStatus(TripStatus.CANCELLED);
    }

    private static void checkStaff(StaffProfile s, Hub hub, LocalDate date) {
        if (!s.getHub().getId().equals(hub.getId()) || !CREW.contains(s.getStaffType())) {
            throw new IllegalArgumentException("Choose staff from your hub.");
        }
        if (s.getStatus() != StaffStatus.ACTIVE) {
            throw new IllegalStateException(s.getFullName() + " is not active.");
        }
        if (s.getStaffType() == StaffType.DRIVER && expired(s.getLicenseExpiry(), date)) {
            throw new IllegalStateException(
                    "The driving license of " + s.getFullName() + " expires before the trip date.");
        }
    }

    private static void checkVehicle(Vehicle v, Hub hub, LocalDate date) {
        if (!v.getHub().getId().equals(hub.getId())) {
            throw new IllegalArgumentException("Choose a vehicle from your hub.");
        }
        if (v.getStatus() != VehicleStatus.AVAILABLE) {
            throw new IllegalStateException(v.getPlateNo() + " is not available.");
        }
        if (expired(v.getInspectionExpiry(), date) || expired(v.getInsuranceExpiry(), date)) {
            throw new IllegalStateException(
                    "The inspection or insurance of " + v.getPlateNo()
                            + " expires before the trip date.");
        }
    }

    private static boolean expired(LocalDate expiry, LocalDate date) {
        return expiry != null && expiry.isBefore(date);
    }

    private static Comparator<ShipmentOrder> route(TripType type) {
        if (type == TripType.PICKUP) {
            return Comparator.comparing(
                            ShipmentOrder::getPickupSlot,
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(o -> o.getPickupWard().getId());
        }

        return Comparator.comparing(o ->
                (o.getStatus() == OrderStatus.RETURNING
                        ? o.getPickupWard()
                        : o.getDeliveryWard()).getId());
    }

    private void validateDriverLicense(StaffProfile driver, LocalDate tripDate) {
        if (driver.getLicenseNo() == null || driver.getLicenseNo().isBlank()) {
            throw new IllegalArgumentException(
                    "Driver does not have a valid driving license number");
        }
        if (driver.getLicenseClass() == null || driver.getLicenseClass().isBlank()) {
            throw new IllegalArgumentException(
                    "Driver does not have a driving license class");
        }
        if (driver.getLicenseExpiry() == null
                || driver.getLicenseExpiry().isBefore(tripDate)) {
            throw new IllegalArgumentException(
                    "Driver's driving license is missing or expired");
        }
    }

    private void validateVehicle(Vehicle vehicle, Long hubId, LocalDate tripDate) {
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
                    "Vehicle inspection document is missing or expired");
        }
        if (vehicle.getInsuranceExpiry() == null
                || vehicle.getInsuranceExpiry().isBefore(tripDate)) {
            throw new IllegalArgumentException(
                    "Vehicle insurance document is missing or expired");
        }
    }

    private boolean hasDriverScheduleConflict(LocalDate date, String shift,
                                              Long staffId, Collection<TripStatus> statuses) {
        return trips
                .existsByTripDateAndShiftCodeAndPrimaryStaff_IdAndStatusInAndPrimaryStaffResponseNot(
                        date, shift, staffId, statuses, REJECTED);
    }

    private boolean hasDeliveryScheduleConflict(LocalDate date, String shift,
                                                Long staffId, Collection<TripStatus> statuses) {
        return trips
                .existsByTripDateAndShiftCodeAndAssistantStaff_IdAndStatusInAndAssistantStaffResponseNot(
                        date, shift, staffId, statuses, REJECTED);
    }

    private boolean hasVehicleScheduleConflict(LocalDate date, String shift,
                                               Long vehicleId, Collection<TripStatus> statuses) {
        return trips
                .existsByTripDateAndShiftCodeAndVehicle_IdAndStatusInAndPrimaryStaffResponseNotAndAssistantStaffResponseNot(
                        date, shift, vehicleId, statuses, REJECTED, REJECTED);
    }

    private boolean isLicenseClassCompatible(String driverLicenseClass, String requiredLicenseClass) {
        if (driverLicenseClass == null || requiredLicenseClass == null) {
            return false;
        }

        Map<String, Set<String>> compatibleClasses = Map.of(
                "B", Set.of("B", "C1", "C", "D1", "D2", "D"),
                "C1", Set.of("C1", "C", "D1", "D2", "D"),
                "C", Set.of("C", "D1", "D2", "D")
        );

        Set<String> acceptedClasses = compatibleClasses.get(
                requiredLicenseClass.trim().toUpperCase());

        return acceptedClasses != null
                && acceptedClasses.contains(driverLicenseClass.trim().toUpperCase());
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

        } while (trips.existsByTripCode(tripCode));

        return tripCode;
    }
}