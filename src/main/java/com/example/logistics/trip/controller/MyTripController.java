package com.example.logistics.trip.controller;

import com.example.logistics.trip.service.TripService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

@Controller
@RequiredArgsConstructor
@RequestMapping("/my/trips")
public class MyTripController {

    private final TripService tripService;

    // Danh sách chuyến xe được phân công
    @GetMapping
    public String myTrips(Principal principal, Model model) {
        model.addAttribute(
                "trips",
                tripService.getMyTrips(principal.getName())
        );

        return "trip/my-trips";
    }

    // Chấp nhận chuyến xe
    @PostMapping("/{tripId}/accept")
    public String acceptTrip(
            @PathVariable Long tripId,
            Principal principal,
            RedirectAttributes redirectAttributes
    ) {
        try {
            tripService.respondToTrip(
                    principal.getName(),
                    tripId,
                    true,
                    null
            );

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "You have accepted the trip."
            );

        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    e.getMessage()
            );
        }

        return "redirect:/my/trips";
    }

    // Từ chối chuyến xe
    @PostMapping("/{tripId}/reject")
    public String rejectTrip(
            @PathVariable Long tripId,
            @RequestParam(required = false) String rejectReason,
            Principal principal,
            RedirectAttributes redirectAttributes
    ) {
        try {
            tripService.respondToTrip(
                    principal.getName(),
                    tripId,
                    false,
                    rejectReason
            );

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "You have rejected the trip."
            );

        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    e.getMessage()
            );
        }

        return "redirect:/my/trips";
    }
}