package com.example.logistics.fleet.controller;

import com.example.logistics.entities.StaffProfile;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.service.LeaveRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;

@Controller
@RequiredArgsConstructor
public class LeaveRequestController {

    private final LeaveRequestService leaveRequestService;
    private final DispatcherStaffRepository dispatcherStaffRepository;

    // Dispatcher xem danh sách đơn nghỉ phép
    @GetMapping("/dispatch/leave-requests")
    public String listRequests(
            Principal principal,
            Model model
    ) {
        StaffProfile dispatcher = dispatcherStaffRepository
                .findByLoginEmail(principal.getName())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Dispatcher profile not found."
                ));

        model.addAttribute(
                "leaveRequests",
                leaveRequestService.getPendingRequests(
                        dispatcher.getHub().getId()
                )
        );

        model.addAttribute("hub", dispatcher.getHub());

        return "fleet/leave-requests";
    }

    // Dispatcher duyệt đơn
    @PostMapping("/dispatch/leave-requests/{requestId}/approve")
    public String approveRequest(
            @PathVariable Long requestId,
            Principal principal,
            RedirectAttributes redirectAttributes
    ) {
        try {
            String message = leaveRequestService.approveRequest(
                    requestId,
                    principal.getName()
            );

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    message
            );
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    e.getMessage()
            );
        }

        return "redirect:/dispatch/leave-requests";
    }

    // Dispatcher từ chối đơn
    @PostMapping("/dispatch/leave-requests/{requestId}/reject")
    public String rejectRequest(
            @PathVariable Long requestId,
            Principal principal,
            RedirectAttributes redirectAttributes
    ) {
        try {
            leaveRequestService.rejectRequest(
                    requestId,
                    principal.getName()
            );

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Leave request rejected successfully."
            );
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    e.getMessage()
            );
        }

        return "redirect:/dispatch/leave-requests";
    }

    // Driver/Delivery xem đơn nghỉ phép của mình
    @GetMapping("/my/leave-requests")
    public String myRequests(
            Principal principal,
            Model model
    ) {
        model.addAttribute(
                "leaveRequests",
                leaveRequestService.getMyRequests(principal.getName())
        );

        return "fleet/my-leave-requests";
    }

    // Driver/Delivery gửi đơn nghỉ phép
    @PostMapping("/my/leave-requests")
    public String createRequest(
            Principal principal,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate,
            @RequestParam String reason,
            RedirectAttributes redirectAttributes
    ) {
        try {
            leaveRequestService.createRequest(
                    principal.getName(),
                    fromDate,
                    toDate,
                    reason
            );

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Leave request submitted successfully."
            );
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    e.getMessage()
            );
        }

        return "redirect:/my/leave-requests";
    }
}
