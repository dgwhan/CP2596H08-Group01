package com.example.logistics.fleet.controller;

import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.WorkScheduleRepository;
import com.example.logistics.fleet.service.ScheduleExcelImportService;
import com.example.logistics.fleet.service.ScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Controller
@RequestMapping("/dispatch/schedules")
@RequiredArgsConstructor
public class ShiftController {

    private final ScheduleService scheduleService;
    private final ScheduleExcelImportService excelImportService;
    private final WorkScheduleRepository scheduleRepository;
    private final DispatcherStaffRepository dispatcherStaffRepository;
    private final DriverRepository driverRepository;

    @GetMapping("/{scheduleId}/shifts")
    public String listShifts(
            @PathVariable Long scheduleId,
            Principal principal,
            Model model,
            RedirectAttributes ra
    ) {
        var dispatcher = dispatcherStaffRepository
                .findByLoginEmail(principal.getName()).orElse(null);

        var schedule = scheduleRepository.findById(scheduleId).orElse(null);

        if (dispatcher == null || dispatcher.getHub() == null
                || schedule == null
                || !schedule.getHub().getId().equals(dispatcher.getHub().getId())) {
            ra.addFlashAttribute("error", "Schedule not found or access denied.");
            return "redirect:/dispatch/schedules";
        }

        model.addAttribute("schedule", schedule);
        model.addAttribute("shifts", scheduleService.getShifts(scheduleId));

        model.addAttribute("staffingStatuses",
                scheduleService.getStaffingStatuses(scheduleId));

        model.addAttribute("staffList",
                driverRepository.findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                        dispatcher.getHub().getId(),
                        StaffStatus.ACTIVE,
                        List.of(StaffType.DRIVER, StaffType.DELIVERY)
                ));

        return "fleet/shifts";
    }

    @PostMapping("/{scheduleId}/shifts")
    public String addShift(
            @PathVariable Long scheduleId,
            Principal principal,
            @RequestParam Long staffId,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate workDate,
            @RequestParam String shiftCode,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
            LocalTime startTime,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
            LocalTime endTime,
            RedirectAttributes ra
    ) {
        var dispatcher = dispatcherStaffRepository
                .findByLoginEmail(principal.getName()).orElse(null);

        var schedule = scheduleRepository.findById(scheduleId).orElse(null);

        if (dispatcher == null || dispatcher.getHub() == null
                || schedule == null
                || !schedule.getHub().getId().equals(dispatcher.getHub().getId())) {
            ra.addFlashAttribute("error", "Schedule not found or access denied.");
            return "redirect:/dispatch/schedules";
        }

        try {
            scheduleService.addShift(
                    scheduleId,
                    staffId,
                    workDate,
                    shiftCode,
                    startTime,
                    endTime
            );

            ra.addFlashAttribute("success", "Shift assigned successfully.");

        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/dispatch/schedules/" + scheduleId + "/shifts";
    }

    @PostMapping("/{scheduleId}/shifts/import")
    public String importShifts(
            @PathVariable Long scheduleId,
            @RequestParam("file") MultipartFile file,
            Principal principal,
            RedirectAttributes ra
    ) {
        var dispatcher = dispatcherStaffRepository
                .findByLoginEmail(principal.getName()).orElse(null);

        var schedule = scheduleRepository.findById(scheduleId).orElse(null);

        if (dispatcher == null || dispatcher.getHub() == null
                || schedule == null
                || !schedule.getHub().getId().equals(dispatcher.getHub().getId())) {
            ra.addFlashAttribute("error", "Schedule not found or access denied.");
            return "redirect:/dispatch/schedules";
        }

        try {
            var result = excelImportService.importShifts(scheduleId, file);

            if (result.importedCount() > 0) {
                ra.addFlashAttribute(
                        "success",
                        "Imported " + result.importedCount()
                                + " shift(s) successfully."
                );
            }

            if (!result.errors().isEmpty()) {
                ra.addFlashAttribute("importErrors", result.errors());
            }

            if (result.importedCount() == 0 && result.errors().isEmpty()) {
                ra.addFlashAttribute("error", "No valid data found in Excel file.");
            }

        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/dispatch/schedules/" + scheduleId + "/shifts";
    }

    @PostMapping("/{scheduleId}/shifts/auto-generate")
    public String autoGenerateShifts(
            @PathVariable Long scheduleId,
            Principal principal,
            @RequestParam String shiftCode,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
            LocalTime startTime,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
            LocalTime endTime,
            RedirectAttributes ra
    ) {
        var dispatcher = dispatcherStaffRepository
                .findByLoginEmail(principal.getName()).orElse(null);

        var schedule = scheduleRepository.findById(scheduleId).orElse(null);

        if (dispatcher == null || dispatcher.getHub() == null
                || schedule == null
                || !schedule.getHub().getId().equals(dispatcher.getHub().getId())) {
            ra.addFlashAttribute("error", "Schedule not found or access denied.");
            return "redirect:/dispatch/schedules";
        }

        try {
            var result = scheduleService.autoGenerateShifts(
                    scheduleId,
                    dispatcher.getHub().getId(),
                    shiftCode,
                    startTime,
                    endTime
            );

            ra.addFlashAttribute(
                    "success",
                    "Generated " + result.createdCount() + " shift(s)."
            );

            if (!result.warnings().isEmpty()) {
                ra.addFlashAttribute("autoWarnings", result.warnings());
            }

        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/dispatch/schedules/" + scheduleId + "/shifts";
    }
}
