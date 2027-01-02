package com.example.logistics.fleet.controller;

import com.example.logistics.entities.enums.TripStatus;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.entities.enums.VehicleStatus;
import com.example.logistics.fleet.job.DocumentExpiryJob;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.security.Principal;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class DispatchController {
    private final DispatcherStaffRepository staff;
    private final DriverRepository drivers;
    private final VehicleRepository vehicles;
    private final DocumentExpiryJob expiryJob;
    private final ShipmentOrderRepository orders;
    private final TripRepository trips;

    @org.springframework.beans.factory.annotation.Autowired
    private com.example.logistics.trip.service.IncidentService incidents;

    @GetMapping("/dispatch")
    public String overview(Principal principal, Model model) {
        var hub = principal == null ? null
                : staff.findByLoginEmail(principal.getName())
                .map(s -> s.getHub()).orElse(null);

        model.addAttribute("hub", hub);

        if (hub == null) {
            model.addAttribute("ordersToConfirm", 0L);
            model.addAttribute("waitingOrders", List.of());
            model.addAttribute("tripsInProgress", 0L);
            model.addAttribute("draftTrips", 0L);
            model.addAttribute("assignedTrips", 0L);
            model.addAttribute("activeTrips", 0L);
            model.addAttribute("openIncidents", 0L);
            model.addAttribute("tripsToday", 0L);
            model.addAttribute("completedTrips", 0L);
            model.addAttribute("driversCount", 0);
            model.addAttribute("deliveryCount", 0);
            model.addAttribute("vehiclesCount", 0L);
            model.addAttribute("trips", List.of());
            model.addAttribute("alerts", List.of());
            model.addAttribute("reassignmentWarnings", List.of());
            return "fleet/overview";
        }

        Long hubId = hub.getId();

        var hubTrips = trips.findByHub_IdOrderByTripDateDescIdDesc(hubId);
        var waitingOrders = orders.findAvailableForTripByHub(hubId);

        long inProgress = hubTrips.stream()
                .filter(t -> t.getStatus() == TripStatus.IN_PROGRESS)
                .count();

        long draft = hubTrips.stream()
                .filter(t -> t.getStatus() == TripStatus.DRAFT)
                .count();

        long assigned = hubTrips.stream()
                .filter(t -> t.getStatus() == TripStatus.ASSIGNED)
                .count();

        long active = draft + assigned + inProgress;

        long completed = hubTrips.stream()
                .filter(t -> t.getStatus() == TripStatus.COMPLETED)
                .count();

        var activeStaff = drivers.findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                hubId,
                StaffStatus.ACTIVE,
                List.of(StaffType.DRIVER, StaffType.DELIVERY)
        );

        long driversCount = activeStaff.stream()
                .filter(s -> s.getStaffType() == StaffType.DRIVER)
                .count();

        long deliveryCount = activeStaff.stream()
                .filter(s -> s.getStaffType() == StaffType.DELIVERY)
                .count();

        long vehiclesCount = vehicles.countByHub_IdAndStatusIn(
                hubId,
                List.of(VehicleStatus.AVAILABLE, VehicleStatus.IN_USE)
        );

        model.addAttribute("ordersToConfirm", orders.countPendingByHub(hubId));
        model.addAttribute("waitingOrders", waitingOrders);
        model.addAttribute("openIncidents", incidents.countOpen(hubId));
        var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        model.addAttribute("tripsToday", hubTrips.stream()
                .filter(t -> today.equals(t.getTripDate()) && t.getStatus() != TripStatus.CANCELLED)
                .count());
        model.addAttribute("tripsInProgress", inProgress);
        model.addAttribute("draftTrips", draft);
        model.addAttribute("assignedTrips", assigned);
        model.addAttribute("activeTrips", active);
        model.addAttribute("completedTrips", completed);
        model.addAttribute("driversCount", driversCount);
        model.addAttribute("deliveryCount", deliveryCount);
        model.addAttribute("vehiclesCount", vehiclesCount);
        model.addAttribute("trips", hubTrips);

        model.addAttribute("alerts", expiryJob.alertsForHub(hubId));
        model.addAttribute("reassignmentWarnings",
                expiryJob.tripReassignmentWarningsForHub(hubId));

        return "fleet/overview";
    }
}