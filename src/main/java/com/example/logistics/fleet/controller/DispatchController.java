package com.example.logistics.fleet.controller;

import com.example.logistics.fleet.job.DocumentExpiryJob;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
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
    private final DocumentExpiryJob expiryJob;

    @GetMapping("/dispatch")
    public String overview(Principal principal, Model model) {
        var hub = staff.findByLoginEmail(principal.getName()).map(s -> s.getHub()).orElse(null);
        model.addAttribute("hub", hub);
        model.addAttribute("alerts", hub == null ? List.of() : expiryJob.alertsForHub(hub.getId()));
        return "fleet/overview";
    }
}