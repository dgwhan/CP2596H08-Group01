package com.example.logistics.fleet.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.fleet.service.AccountRequestService;
import com.example.logistics.fleet.service.ShipperService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;

@Controller
@RequestMapping("/staff/shippers")
@RequiredArgsConstructor
public class ShipperController {
    private final ShipperService service;
    private final DriverRepository staff;
    private final FleetHubRepository hubs;
    private final DispatcherStaffRepository dispatchers;
    private final AccountRequestService accountRequests;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q,
                       @RequestParam(required = false) Long hubId,
                       @RequestParam(required = false) Long edit,
                       Principal principal, Model model) {
        var hubList = hubs.findByIsActiveTrueOrderByName();
        var editing = edit == null ? null : staff.findOne(edit, StaffType.DELIVERY).orElse(null);
        if (hubId == null && editing != null) hubId = editing.getHub().getId();
        if (hubId == null && principal != null) {
            hubId = dispatchers.findByLoginEmail(principal.getName())
                    .map(s -> s.getHub().getId()).orElse(null);
        }
        if (hubId == null && !hubList.isEmpty()) {
            hubId = hubList.get(0).getId();
        }

        model.addAttribute("q", q);
        model.addAttribute("hubId", hubId);
        model.addAttribute("editing", editing);
        model.addAttribute("hubs", hubList);
        model.addAttribute("wards", hubId == null ? List.of() : service.wardsOfHub(hubId));
        model.addAttribute("selected", editing == null ? List.of() : service.wardIdsOf(edit));
        model.addAttribute("shippers", staff.search(StaffType.DELIVERY, q.trim()));
        model.addAttribute("wardNames", service.wardNamesByStaff());
        model.addAttribute("statuses", StaffStatus.values());
        model.addAttribute("requested", accountRequests.requestedStaffIds());
        return "fleet/shippers";
    }

    @PostMapping
    public String save(@RequestParam(required = false) Long id, @RequestParam(required = false) Long hubId,
                       @RequestParam String employeeCode, @RequestParam String fullName,
                       @RequestParam String phone, @RequestParam String vehicleType,
                       @RequestParam(required = false) Integer dailyCapacity,
                       @RequestParam(required = false) List<Long> wardIds,
                       @RequestParam(required = false) StaffStatus status,
                       @RequestParam(required = false) String statusNote,
                       RedirectAttributes ra) {
        String back = "/staff/shippers" + (id != null ? "?edit=" + id : (hubId != null ? "?hubId=" + hubId : ""));
        return Forms.submit(ra, back, () -> service.save(id, hubId, employeeCode, fullName, phone,
                vehicleType, dailyCapacity, wardIds, status, statusNote));
    }
}