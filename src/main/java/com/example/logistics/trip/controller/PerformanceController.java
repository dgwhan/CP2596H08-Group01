package com.example.logistics.trip.controller;

import com.example.logistics.common.excel.ExcelSheets;
import com.example.logistics.trip.service.IncidentService;
import com.example.logistics.trip.service.PerformanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.LocalDate;

@Controller
@RequestMapping("/dispatch/performance")
@RequiredArgsConstructor
public class PerformanceController {
    private final PerformanceService service;
    private final IncidentService hubs;

    @GetMapping
    public String page(Principal p,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       Model model) {
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(29);
        Long hubId = hubs.hubOf(p.getName());
        model.addAttribute("from", start);
        model.addAttribute("to", end);
        model.addAttribute("staff", service.staff(hubId, start, end));
        model.addAttribute("vehicles", service.vehicles(hubId, start, end));
        return "trip/performance";
    }

    @GetMapping("/excel")
    public ResponseEntity<byte[]> excel(Principal p,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, ExcelSheets.CONTENT_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=performance_" + from + "_" + to + ".xlsx")
                .body(service.excel(hubs.hubOf(p.getName()), from, to));
    }
}