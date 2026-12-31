package com.example.logistics.fleet.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.fleet.job.DocumentExpiryJob;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.fleet.service.AccountRequestService;
import com.example.logistics.fleet.service.DriverService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

@Controller
@RequestMapping("/staff/drivers")
@RequiredArgsConstructor
public class DriverController {
    private final DriverService service;
    private final DriverRepository drivers;
    private final FleetHubRepository hubs;
    private final AccountRequestService accountRequests;
    private final DocumentExpiryJob expiryJob;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q,
                       @RequestParam(required = false) Long edit, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("drivers", drivers.search(StaffType.DRIVER, q.trim()));
        model.addAttribute("editing", edit == null ? null : drivers.findOne(edit, StaffType.DRIVER).orElse(null));
        model.addAttribute("hubs", hubs.findByIsActiveTrueOrderByName());
        model.addAttribute("statuses", StaffStatus.values());
        model.addAttribute("requested", accountRequests.requestedStaffIds());
        model.addAttribute("warningDays", expiryJob.warningDays());
        return "fleet/drivers";
    }

    @PostMapping
    public String save(@RequestParam(required = false) Long id,
                       @RequestParam(required = false) Long hubId,
                       @RequestParam String employeeCode,
                       @RequestParam String fullName,
                       @RequestParam String phone,
                       @RequestParam String licenseNo,
                       @RequestParam String licenseClass,
                       @RequestParam(required = false)
                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate licenseExpiry,
                       @RequestParam(required = false) StaffStatus status,
                       @RequestParam(required = false) String statusNote,
                       RedirectAttributes ra) {

        String back = id == null
                ? "/staff/drivers"
                : "/staff/drivers?edit=" + id;

        return Forms.submit(ra, back, () -> service.save(
                id, hubId, employeeCode, fullName, phone,
                licenseNo, licenseClass, licenseExpiry, status, statusNote
        ));
    }
}
