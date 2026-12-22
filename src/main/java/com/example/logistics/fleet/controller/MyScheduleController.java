package com.example.logistics.fleet.controller;

import com.example.logistics.entities.enums.ScheduleStatus;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.ShiftRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.security.Principal;

@Controller
@RequestMapping("/my")
@RequiredArgsConstructor
public class MyScheduleController {

    private final DriverRepository driverRepository;
    private final ShiftRepository shiftRepository;

    @GetMapping("/schedules")
    public String mySchedules(
            Principal principal,
            Model model
    ) {
        var staff = driverRepository.findByUserEmail(principal.getName())
                .orElseThrow(() -> new IllegalArgumentException(
                        "No staff profile is linked to this account."
                ));

        model.addAttribute("staff", staff);
        model.addAttribute(
                "shifts",
                shiftRepository.findMyShiftsByScheduleStatus(
                        staff.getId(),
                        ScheduleStatus.PUBLISHED
                )
        );

        return "fleet/my-schedules";
    }
}