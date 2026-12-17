package com.example.logistics.fleet.controller;

import com.example.logistics.fleet.service.ResourceHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/dispatch/history")
@RequiredArgsConstructor
public class FleetHistoryController {
    private final ResourceHistoryService history;

    @GetMapping
    public String history(@RequestParam(defaultValue = "ALL") String type, Model model) {
        model.addAttribute("type", type.toUpperCase());
        model.addAttribute("history", history.findHistory(type));
        model.addAttribute("summary", history.statusSummary());
        return "fleet/history";
    }
}