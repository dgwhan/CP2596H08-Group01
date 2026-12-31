package com.example.logistics.trip.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.TripShipment;
import com.example.logistics.entities.enums.FailReason;
import com.example.logistics.entities.enums.TripStatus;
import com.example.logistics.order.service.DeliveryRequestService;
import com.example.logistics.trip.repository.TripRepository;
import com.example.logistics.trip.repository.TripShipmentRepository;
import com.example.logistics.trip.service.FieldService;
import com.example.logistics.trip.service.TripService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;

/** EXE-1, EXE-3, EXE-4, phía Driver và Delivery. */
@Controller
@RequestMapping("/my/trips")
@RequiredArgsConstructor
public class MyTripController {
    private final FieldService service;
    private final TripService tripService;
    private final TripRepository trips;
    private final TripShipmentRepository stops;
    private final DeliveryRequestService requests;

    @GetMapping
    public String list(Principal p, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("trips", trips.findMine(tripService.staffOf(p.getName()).getId(),
                PageRequest.of(Math.max(page, 0), 20, Sort.by("tripDate", "id").descending())));
        return "trip/my-list";
    }

    @GetMapping("/{id}")
    public String detail(Principal p, @PathVariable Long id, Model model) {
        StaffProfile me = tripService.staffOf(p.getName());
        model.addAttribute("trip", trips.findWithCrewById(id)
                .filter(t -> t.getStatus() != TripStatus.CANCELLED && t.hasCrew(me))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        List<TripShipment> list = stops.findByTripIdOrderByStopSeq(id);
        model.addAttribute("stops", list);
        model.addAttribute("redeliveries", requests.redeliveryNotes(list.stream().map(s -> s.getOrder().getId()).toList()));
        model.addAttribute("reasons", FailReason.values());
        return "trip/my-detail";
    }

    @PostMapping("/{id}/start")
    public String start(Principal p, @PathVariable Long id, RedirectAttributes ra) {
        return Forms.submit(ra, "/my/trips/" + id, () -> service.start(p.getName(), id));
    }

    @PostMapping("/{id}/stops/{stopId}/picked-up")
    public String pickedUp(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                           @RequestParam String code, @RequestParam int packages, RedirectAttributes ra) {
        return Forms.submit(ra, "/my/trips/" + id, () -> service.pickedUp(p.getName(), id, stopId, code, packages));
    }

    @PostMapping("/{id}/stops/{stopId}/pickup-failed")
    public String pickupFailed(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                               @RequestParam String reason, RedirectAttributes ra) {
        return Forms.submit(ra, "/my/trips/" + id, () -> service.pickupFailed(p.getName(), id, stopId, reason));
    }

    @PostMapping("/{id}/stops/{stopId}/delivered")
    public String delivered(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                            @RequestParam(required = false) BigDecimal collected, @RequestParam MultipartFile photo,
                            @RequestParam(required = false) BigDecimal lat, @RequestParam(required = false) BigDecimal lng,
                            RedirectAttributes ra) {
        return Forms.submit(ra, "/my/trips/" + id,
                () -> service.delivered(p.getName(), id, stopId, collected, photo, lat, lng));
    }

    @PostMapping("/{id}/stops/{stopId}/delivery-failed")
    public String deliveryFailed(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                                 @RequestParam FailReason reason, @RequestParam(required = false) String note,
                                 @RequestParam(required = false) MultipartFile photo,
                                 @RequestParam(required = false) BigDecimal lat, @RequestParam(required = false) BigDecimal lng,
                                 RedirectAttributes ra) {
        return Forms.submit(ra, "/my/trips/" + id,
                () -> service.deliveryFailed(p.getName(), id, stopId, reason, note, photo, lat, lng));
    }

    @PostMapping("/{id}/stops/{stopId}/returned")
    public String returned(Principal p, @PathVariable Long id, @PathVariable Long stopId, RedirectAttributes ra) {
        return Forms.submit(ra, "/my/trips/" + id, () -> service.returned(p.getName(), id, stopId));
    }

    @PostMapping("/{id}/stops/{stopId}/return-failed")
    public String returnFailed(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                               @RequestParam String reason, RedirectAttributes ra) {
        return Forms.submit(ra, "/my/trips/" + id, () -> service.returnFailed(p.getName(), id, stopId, reason));
    }
}
