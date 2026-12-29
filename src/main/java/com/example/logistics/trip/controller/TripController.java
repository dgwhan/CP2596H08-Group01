package com.example.logistics.trip.controller;

import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.Trip;
import com.example.logistics.entities.TripShipment;
import com.example.logistics.entities.Vehicle;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.entities.enums.TripType;
import com.example.logistics.entities.enums.VehicleStatus;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.dto.TripCreateForm;
import com.example.logistics.trip.service.TripService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequiredArgsConstructor
@RequestMapping("/trips")
public class TripController {

    private final TripService tripService;
    private final DispatcherStaffRepository dispatcherStaffRepository;
    private final DriverRepository driverRepository;
    private final VehicleRepository vehicleRepository;
    private final ShipmentOrderRepository shipmentOrderRepository;

    // Trip list
    @GetMapping
    public String tripList(Authentication authentication, Model model) {
        StaffProfile dispatcher = dispatcherStaffRepository
                .findByLoginEmail(authentication.getName())
                .orElseThrow(() -> new IllegalArgumentException("Dispatcher not found"));

        Long hubId = dispatcher.getHub().getId();

        List<Trip> trips = tripService.getTripsByHub(hubId);

        model.addAttribute("trips", trips);

        return "trip/list";
    }

    // Create trip form
    @GetMapping("/new")
    public String createTripForm(Authentication authentication, Model model) {
        StaffProfile dispatcher = dispatcherStaffRepository
                .findByLoginEmail(authentication.getName())
                .orElseThrow(() -> new IllegalArgumentException("Dispatcher not found"));

        Long hubId = dispatcher.getHub().getId();

        TripCreateForm form = new TripCreateForm();
        form.setTripType(TripType.DELIVERY);
        form.setTripDate(LocalDate.now());

        List<StaffProfile> drivers = driverRepository
                .findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                        hubId,
                        StaffStatus.ACTIVE,
                        List.of(StaffType.DRIVER)
                );

        List<StaffProfile> deliveries = driverRepository
                .findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                        hubId,
                        StaffStatus.ACTIVE,
                        List.of(StaffType.DELIVERY)
                );

        model.addAttribute("form", form);
        model.addAttribute("tripTypes", TripType.values());
        model.addAttribute("drivers", drivers);
        model.addAttribute("deliveries", deliveries);
        model.addAttribute("vehicles", getAvailableVehicles(hubId, form.getTripDate()));

        List<ShipmentOrder> availableOrders =
                shipmentOrderRepository.findAvailableForTripByHub(hubId);

        if (!availableOrders.isEmpty()) {
            availableOrders = shipmentOrderRepository
                    .findWithPickupWardByIdIn(
                            availableOrders.stream()
                                    .map(ShipmentOrder::getId)
                                    .toList()
                    );
        }

        model.addAttribute("availableOrders", availableOrders);

        return "trip/create";
    }

    // Save trip
    @PostMapping
    public String createTrip(
            @ModelAttribute("form") TripCreateForm form,
            Authentication authentication,
            Model model
    ) {
        StaffProfile dispatcher = dispatcherStaffRepository
                .findByLoginEmail(authentication.getName())
                .orElseThrow(() -> new IllegalArgumentException("Dispatcher not found"));

        try {
            Trip trip = tripService.createTrip(
                    authentication.getName(),
                    form.getTripType(),
                    form.getTripDate(),
                    form.getShiftCode(),
                    form.getVehicleId(),
                    form.getDriverId(),
                    form.getDeliveryId(),
                    form.getOrderIds(),
                    form.getNote()
            );

            return "redirect:/trips/" + trip.getId();

        } catch (IllegalArgumentException e) {
            Long hubId = dispatcher.getHub().getId();

            List<StaffProfile> drivers = driverRepository
                    .findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                            hubId,
                            StaffStatus.ACTIVE,
                            List.of(StaffType.DRIVER)
                    );

            List<StaffProfile> deliveries = driverRepository
                    .findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                            hubId,
                            StaffStatus.ACTIVE,
                            List.of(StaffType.DELIVERY)
                    );

            List<ShipmentOrder> availableOrders =
                    shipmentOrderRepository.findAvailableForTripByHub(hubId);

            if (!availableOrders.isEmpty()) {
                availableOrders = shipmentOrderRepository
                        .findWithPickupWardByIdIn(
                                availableOrders.stream()
                                        .map(ShipmentOrder::getId)
                                        .toList()
                        );
            }

            LocalDate tripDate = form.getTripDate() != null
                    ? form.getTripDate()
                    : LocalDate.now();

            model.addAttribute("form", form);
            model.addAttribute("tripTypes", TripType.values());
            model.addAttribute("drivers", drivers);
            model.addAttribute("deliveries", deliveries);
            model.addAttribute("vehicles", getAvailableVehicles(hubId, tripDate));
            model.addAttribute("availableOrders", availableOrders);
            model.addAttribute("errorMessage", e.getMessage());

            return "trip/create";
        }
    }

    // Get vehicles with valid documents
    private List<Vehicle> getAvailableVehicles(Long hubId, LocalDate tripDate) {
        return vehicleRepository
                .findByHub_IdAndStatusAndPayloadKgGreaterThanEqualOrderByPlateNo(
                        hubId,
                        VehicleStatus.AVAILABLE,
                        BigDecimal.ZERO
                )
                .stream()
                .filter(vehicle ->
                        vehicle.getInspectionExpiry() != null
                                && !vehicle.getInspectionExpiry().isBefore(tripDate)
                                && vehicle.getInsuranceExpiry() != null
                                && !vehicle.getInsuranceExpiry().isBefore(tripDate)
                )
                .toList();
    }

    // Trip detail
    @GetMapping("/{id}")
    public String tripDetail(
            @PathVariable Long id,
            Authentication authentication,
            Model model
    ) {
        StaffProfile dispatcher = dispatcherStaffRepository
                .findByLoginEmail(authentication.getName())
                .orElseThrow(() -> new IllegalArgumentException("Dispatcher not found"));

        Long hubId = dispatcher.getHub().getId();

        Trip trip = tripService.getTripDetail(id, hubId);
        List<TripShipment> shipments = tripService.getTripShipments(id);

        model.addAttribute("trip", trip);
        model.addAttribute("shipments", shipments);

        return "trip/detail";
    }
}
