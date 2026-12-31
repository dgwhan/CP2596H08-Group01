package com.example.logistics.fleet.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.enums.VehicleStatus;
import com.example.logistics.fleet.job.DocumentExpiryJob;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import com.example.logistics.fleet.service.VehicleService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;

@Controller
@RequestMapping("/vehicles")
@RequiredArgsConstructor
public class VehicleController {
    private final VehicleService service;
    private final VehicleRepository vehicles;
    private final FleetHubRepository hubs;
    private final DocumentExpiryJob expiryJob;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q,
                       @RequestParam(required = false) Long edit, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("vehicles", vehicles.findByPlateNoContainingIgnoreCaseOrderByPlateNo(q.trim()));
        model.addAttribute("editing", edit == null ? null : vehicles.findWithHubById(edit).orElse(null));
        model.addAttribute("hubs", hubs.findByIsActiveTrueOrderByName());
        model.addAttribute("statuses", VehicleStatus.values());
        model.addAttribute("warningDays", expiryJob.warningDays());
        return "fleet/vehicles";
    }

    @PostMapping
    public String save(@RequestParam(required = false) Long id, @RequestParam(required = false) Long hubId,
                       @RequestParam String plateNo, @RequestParam String vehicleType,
                       @RequestParam String requiredLicenseClass,
                       @RequestParam(required = false) BigDecimal payloadKg,
                       @RequestParam(required = false) BigDecimal volumeM3,
                       @RequestParam(required = false) VehicleStatus status, @RequestParam(required = false) String statusNote,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inspectionExpiry,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate insuranceExpiry,
                       RedirectAttributes ra) {
        String back = id == null ? "/vehicles" : "/vehicles?edit=" + id;
        return Forms.submit(ra, back, () -> service.save(id, hubId, plateNo, vehicleType, requiredLicenseClass,
                payloadKg, volumeM3, status, statusNote, inspectionExpiry, insuranceExpiry));
    }
}