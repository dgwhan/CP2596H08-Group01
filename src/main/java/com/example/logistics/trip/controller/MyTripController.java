package com.example.logistics.trip.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.CodCollection;
import com.example.logistics.entities.TripShipment;
import com.example.logistics.entities.enums.FailReason;
import com.example.logistics.entities.enums.TripStatus;
import com.example.logistics.entities.enums.TripStopStatus;
import com.example.logistics.order.service.DeliveryRequestService;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.order.dto.OrderStep;
import com.example.logistics.trip.repository.TripRepository;
import com.example.logistics.trip.repository.CodCollectionRepository;
import com.example.logistics.trip.repository.TripShipmentRepository;
import com.example.logistics.trip.service.FieldService;
import com.example.logistics.trip.service.TripService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Page;
import org.springframework.web.util.UriComponentsBuilder;
import jakarta.servlet.http.HttpServletRequest;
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
import java.util.stream.Collectors;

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
    private final CodCollectionRepository codCollections;
    private final OrderItemRepository items;
    private final OrderStatusHistoryRepository history;

    private static String back(Long id, HttpServletRequest request) {
        String page = request.getParameter("returnPage");
        String query = request.getParameter("returnQuery");
        String status = request.getParameter("returnStatus");
        var url = UriComponentsBuilder.fromPath("/my/trips/" + id);
        if (page != null && page.matches("[0-9]{1,8}")) url.queryParam("page", page);
        if (query != null && query.length() <= 20) url.queryParam("query", query);
        if (status != null && java.util.Arrays.stream(TripStopStatus.values()).anyMatch(s -> s.name().equals(status))) {
            url.queryParam("status", status);
        }
        return url.build().encode().toUriString();
    }

    @GetMapping
    public String list(Principal p, @RequestParam(defaultValue = "0") int page, Model model) {
        Long staffId = tripService.staffOf(p.getName()).getId();
        model.addAttribute("staffId", staffId);
        model.addAttribute("trips", trips.findMine(staffId,
                PageRequest.of(Math.max(page, 0), 20, Sort.by("tripDate", "id").descending())));
        return "trip/my-list";
    }

    @PostMapping("/{id}/response")
    public String respond(Principal p, @PathVariable Long id, @RequestParam boolean accepted,
                          @RequestParam(required = false) String reason, RedirectAttributes ra) {
        return Forms.submit(ra, "/my/trips", () -> tripService.respond(p.getName(), id, accepted, reason));
    }

    @GetMapping("/{id}")
    public String detail(Principal p, @PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "") String query, @RequestParam(defaultValue = "") String status,
                         Model model) {
        StaffProfile me = tripService.staffOf(p.getName());
        model.addAttribute("trip", trips.findWithCrewById(id)
                .filter(t -> t.getStatus() != TripStatus.CANCELLED && t.hasCrew(me))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        query = query.trim();
        if (query.length() > 20 || (!status.isEmpty() && !java.util.Arrays.stream(TripStopStatus.values())
                .anyMatch(s -> s.name().equals(status)))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Page<TripShipment> stopPage = stops.searchStops(id, query, status,
                PageRequest.of(Math.max(page, 0), 20, Sort.by("stopSeq", "id")));
        List<TripShipment> list = stopPage.getContent();
        model.addAttribute("stopPage", stopPage);
        model.addAttribute("stopQuery", query);
        model.addAttribute("stopFilter", status);
        model.addAttribute("stopStatuses", TripStopStatus.values());
        model.addAttribute("stopTotal", stops.countByTripId(id));
        model.addAttribute("stopCompleted", stops.countByTripIdAndStopStatus(id, TripStopStatus.COMPLETED));
        model.addAttribute("stops", list);
        model.addAttribute("redeliveries", requests.redeliveryNotes(list.stream().map(s -> s.getOrder().getId()).toList()));
        var orderIds = list.stream().map(s -> s.getOrder().getId()).toList();
        model.addAttribute("collectedCod", orderIds.isEmpty() ? java.util.Map.of() :
                codCollections.findByOrderIdIn(orderIds).stream().collect(Collectors.toMap(
                        c -> c.getOrder().getId(), CodCollection::getCollectedAmount)));
        model.addAttribute("reasons", FailReason.values());
        return "trip/my-detail";
    }

    @GetMapping("/{id}/stops/{stopId}")
    public String stopDetail(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                             @RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "") String query,
                             @RequestParam(defaultValue = "") String status, Model model) {
        StaffProfile me = tripService.staffOf(p.getName());
        var trip = trips.findWithCrewById(id)
                .filter(t -> t.getStatus() != TripStatus.CANCELLED && t.hasCrew(me))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var stop = stops.findStopDetail(id, stopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Long orderId = stop.getOrder().getId();
        model.addAttribute("trip", trip);
        model.addAttribute("stop", stop);
        model.addAttribute("order", stop.getOrder());
        model.addAttribute("items", items.findByOrderIdOrderById(orderId));
        model.addAttribute("steps", history.findByOrderIdOrderByIdDesc(orderId).stream().map(OrderStep::of).toList());
        model.addAttribute("collection", codCollections.findByOrderIdIn(List.of(orderId)).stream().findFirst().orElse(null));
        model.addAttribute("returnPage", Math.max(0, page));
        model.addAttribute("returnQuery", query.length() <= 20 ? query : "");
        model.addAttribute("returnStatus", java.util.Arrays.stream(TripStopStatus.values())
                .anyMatch(s -> s.name().equals(status)) ? status : "");
        return "trip/stop-detail";
    }

    @PostMapping("/{id}/start")
    public String start(Principal p, @PathVariable Long id, HttpServletRequest request, RedirectAttributes ra) {
        return Forms.submit(ra, back(id, request), () -> service.start(p.getName(), id));
    }

    @PostMapping("/{id}/stops/{stopId}/picked-up")
    public String pickedUp(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                           @RequestParam String code, @RequestParam int packages, HttpServletRequest request, RedirectAttributes ra) {
        return Forms.submit(ra, back(id, request), () -> service.pickedUp(p.getName(), id, stopId, code, packages));
    }

    @PostMapping("/{id}/stops/{stopId}/pickup-failed")
    public String pickupFailed(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                               @RequestParam String reason, HttpServletRequest request, RedirectAttributes ra) {
        return Forms.submit(ra, back(id, request), () -> service.pickupFailed(p.getName(), id, stopId, reason));
    }

    @PostMapping("/{id}/stops/{stopId}/delivered")
    public String delivered(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                            @RequestParam(required = false) BigDecimal collected, @RequestParam MultipartFile photo,
                            @RequestParam(required = false) BigDecimal lat, @RequestParam(required = false) BigDecimal lng,
                            HttpServletRequest request, RedirectAttributes ra) {
        return Forms.submit(ra, back(id, request),
                () -> service.delivered(p.getName(), id, stopId, collected, photo, lat, lng));
    }

    @PostMapping("/{id}/stops/{stopId}/delivery-failed")
    public String deliveryFailed(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                                 @RequestParam FailReason reason, @RequestParam(required = false) String note,
                                 @RequestParam(required = false) MultipartFile photo,
                                 @RequestParam(required = false) BigDecimal lat, @RequestParam(required = false) BigDecimal lng,
                                 HttpServletRequest request, RedirectAttributes ra) {
        return Forms.submit(ra, back(id, request),
                () -> service.deliveryFailed(p.getName(), id, stopId, reason, note, photo, lat, lng));
    }

    @PostMapping("/{id}/stops/{stopId}/returned")
    public String returned(Principal p, @PathVariable Long id, @PathVariable Long stopId, HttpServletRequest request, RedirectAttributes ra) {
        return Forms.submit(ra, back(id, request), () -> service.returned(p.getName(), id, stopId));
    }

    @PostMapping("/{id}/stops/{stopId}/return-failed")
    public String returnFailed(Principal p, @PathVariable Long id, @PathVariable Long stopId,
                               @RequestParam String reason, HttpServletRequest request, RedirectAttributes ra) {
        return Forms.submit(ra, back(id, request), () -> service.returnFailed(p.getName(), id, stopId, reason));
    }
}
