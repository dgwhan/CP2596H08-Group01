package com.example.logistics.tracking.controller;

import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.tracking.service.TransportDemandService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.security.Principal;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class TransportDemandController {

    private final DispatcherStaffRepository staff;
    private final TransportDemandService transportDemandService;

    @GetMapping("/dispatch/transport-demand")
    public String transportDemand(Principal principal, Model model) {
        var dispatcher = principal == null
                ? null
                : staff.findByLoginEmail(principal.getName()).orElse(null);

        var hub = dispatcher == null ? null : dispatcher.getHub();

        model.addAttribute("hub", hub);
        model.addAttribute("demands", hub == null
                ? List.of()
                : transportDemandService.getConfirmedTransportDemand(hub.getId()));

        return "fleet/transport-demand";
    }
}
