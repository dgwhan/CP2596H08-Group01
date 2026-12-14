package com.example.logistics.fleet.controller;

import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.security.Principal;

@Controller
@RequiredArgsConstructor
public class DispatchController {
    private final DispatcherStaffRepository staff;

    @GetMapping("/dispatch")
    public String overview(Principal principal, Model model) {
        model.addAttribute("hub", staff.findByLoginEmail(principal.getName())
                .map(s -> s.getHub()).orElse(null));
        return "fleet/overview";
    }
}