package com.example.logistics.fleet.controller;

import com.example.logistics.entities.enums.ScheduleStatus;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.service.ScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/dispatch/schedules")
@RequiredArgsConstructor
public class ScheduleController {

    private final ScheduleService service;
    private final DispatcherStaffRepository staff;

    @GetMapping
    public String list(
            Principal principal,
            @RequestParam(required = false) String periodType,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String status,
            Model model
    ) {
        var dispatcher = staff.findByLoginEmail(principal.getName())
                .orElse(null);

        model.addAttribute("periodType", periodType);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("status", status);

        if (dispatcher == null || dispatcher.getHub() == null) {
            model.addAttribute("schedules", List.of());
            model.addAttribute("hub", null);
            return "fleet/schedules";
        }

        ScheduleStatus scheduleStatus = null;

        if (status != null && !status.isBlank()) {
            try {
                scheduleStatus = ScheduleStatus.valueOf(
                        status.trim().toUpperCase()
                );
            }catch (IllegalArgumentException e) {
    model.addAttribute("error", "Trạng thái tìm kiếm không hợp lệ.");
    model.addAttribute("hub", dispatcher.getHub());
    model.addAttribute("schedules", List.of());
    return "fleet/schedules";
}
        }

        if (fromDate != null && toDate != null
                && toDate.isBefore(fromDate)) {
            model.addAttribute(
                    "error",
                    "To date phải lớn hơn hoặc bằng From date."
            );
            model.addAttribute("hub", dispatcher.getHub());
            model.addAttribute("schedules", List.of());
            return "fleet/schedules";
        }

        model.addAttribute("hub", dispatcher.getHub());
        model.addAttribute(
                "schedules",
                service.searchSchedules(
                        dispatcher.getHub().getId(),
                        periodType,
                        fromDate,
                        toDate,
                        scheduleStatus
                )
        );

        return "fleet/schedules";
    }

    @PostMapping
    public String create(
            Principal principal,
            @RequestParam String periodType,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate,
            RedirectAttributes ra
    ) {
        var dispatcher = staff.findByLoginEmail(principal.getName())
                .orElse(null);

        if (dispatcher == null || dispatcher.getHub() == null) {
            ra.addFlashAttribute(
                    "error",
                    "Không tìm thấy Hub của Dispatcher."
            );
            return "redirect:/dispatch/schedules";
        }

        try {
            service.createSchedule(
                    dispatcher.getHub().getId(),
                    periodType,
                    fromDate,
                    toDate
            );
            ra.addFlashAttribute(
                    "success",
                    "Tạo lịch làm việc thành công."
            );
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/dispatch/schedules";
    }
        @PostMapping("/{id}/publish")
    public String publish(
            @PathVariable Long id,
            Principal principal,
            RedirectAttributes ra
    ) {
        var dispatcher = staff.findByLoginEmail(principal.getName())
                .orElse(null);

        if (dispatcher == null || dispatcher.getHub() == null) {
            ra.addFlashAttribute(
                    "error",
                    "Không tìm thấy Hub của Dispatcher."
            );
            return "redirect:/dispatch/schedules";
        }

        try {
            service.publishSchedule(id, dispatcher.getHub().getId());

            ra.addFlashAttribute(
                    "success",
                    "Công bố lịch làm việc thành công."
            );
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/dispatch/schedules";
    }
}