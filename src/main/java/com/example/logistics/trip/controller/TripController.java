package com.example.logistics.trip.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.Hub;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.TripType;
import com.example.logistics.order.service.DeliveryRequestService;
import com.example.logistics.trip.repository.TripRepository;
import com.example.logistics.trip.repository.TripShipmentRepository;
import com.example.logistics.trip.service.TripService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

/** DSP-3, phía Dispatcher. */
@Controller
@RequestMapping("/trips")
@RequiredArgsConstructor
public class TripController {
    private final TripService service;
    private final TripRepository trips;
    private final TripShipmentRepository stops;
    private final DeliveryRequestService requests;

    @GetMapping
    public String list(Principal p, @RequestParam(defaultValue = "0") int page, Model model) {
        Hub hub = service.staffOf(p.getName()).getHub();
        model.addAttribute("hub", hub);
        model.addAttribute("trips", trips.findByHubId(hub.getId(),
                PageRequest.of(Math.max(page, 0), 20, Sort.by("tripDate", "id").descending())));
        return "trip/list";
    }

    @GetMapping("/new")
    public String form(Principal p, @RequestParam(defaultValue = "PICKUP") TripType type, Model model) {
        if (type == TripType.LINEHAUL) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Hub hub = service.staffOf(p.getName()).getHub();
        model.addAttribute("hub", hub);
        model.addAttribute("type", type);
        List<ShipmentOrder> pool = service.pool(type, hub.getId());
        model.addAttribute("orders", pool);
        model.addAttribute("redeliveries", requests.redeliveryNotes(pool.stream().map(ShipmentOrder::getId).toList()));
        model.addAttribute("crew", service.crew(hub.getId()));
        model.addAttribute("vehicles", trips.availableVehicles(hub.getId()));
        model.addAttribute("shifts", TripService.SHIFTS);
        model.addAttribute("today", LocalDate.now());
        return "trip/form";
    }

    @PostMapping
    public String create(Principal p, @RequestParam TripType type,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @RequestParam String shift, @RequestParam Long staffId,
                         @RequestParam(required = false) Long assistantId, @RequestParam Long vehicleId,
                         @RequestParam(required = false) List<String> waybills, RedirectAttributes ra) {
        try {
            Long id = service.create(p.getName(), type, date, shift, staffId, assistantId, vehicleId, waybills);
            ra.addFlashAttribute("ok", "Trip created.");
            return "redirect:/trips/" + id;
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/trips/new?type=" + type;
        }
    }

    @GetMapping("/{id}")
    public String detail(Principal p, @PathVariable Long id, Model model) {
        Long hubId = service.staffOf(p.getName()).getHub().getId();
        var trip = trips.findWithCrewById(id).filter(t -> t.getHub().getId().equals(hubId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("trip", trip);
        if (trip.getStatus() == com.example.logistics.entities.enums.TripStatus.DRAFT) {
            model.addAttribute("crew", service.crew(hubId));
        }
        model.addAttribute("stops", stops.findByTripIdOrderByStopSeq(id));
        return "trip/detail";
    }

    @PostMapping("/{id}/reassign")
    public String reassign(Principal p, @PathVariable Long id, @RequestParam Long primaryId,
                           @RequestParam(required = false) Long assistantId, RedirectAttributes ra) {
        return Forms.submit(ra, "/trips/" + id, () -> service.reassign(p.getName(), id, primaryId, assistantId));
    }

    @PostMapping("/{id}/cancel")
    public String cancel(Principal p, @PathVariable Long id, @RequestParam String reason, RedirectAttributes ra) {
        return Forms.submit(ra, "/trips/" + id, () -> service.cancel(p.getName(), id, reason));
    }
}
