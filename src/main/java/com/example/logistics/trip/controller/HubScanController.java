package com.example.logistics.trip.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.Hub;
import com.example.logistics.entities.enums.ScanType;
import com.example.logistics.trip.repository.ScanEventRepository;
import com.example.logistics.trip.service.HubScanService;
import com.example.logistics.trip.service.TripService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

/** EXE-2: máy quét mã vạch gõ mã vào ô nhập rồi Enter, nên dùng được như nhập tay. */
@Controller
@RequestMapping("/scan")
@RequiredArgsConstructor
public class HubScanController {
    private final HubScanService service;
    private final TripService tripService;
    private final ScanEventRepository scans;
    private final com.example.logistics.trip.service.ScanAlertService alerts;

    @GetMapping
    public String page(Principal p, @RequestParam(defaultValue = "HUB_IN") ScanType type, Model model) {
        Hub hub = tripService.staffOf(p.getName()).getHub();
        model.addAttribute("hub", hub);
        model.addAttribute("type", type);
        model.addAttribute("scans", scans.findTop20ByHubIdAndScanTypeInOrderByIdDesc(hub.getId(), HubScanService.HUB_SCANS));
        return "trip/scan";
    }

    @PostMapping
    public String scan(Principal p, @RequestParam String code, @RequestParam ScanType type, RedirectAttributes ra) {
        return Forms.submit(ra, "/scan?type=" + type, () -> {
            try {
                service.scan(p.getName(), code, type);
            } catch (IllegalArgumentException | IllegalStateException e) {
                // Giao dịch quét đã rollback, ghi cảnh báo riêng. Đơn đang chờ chuyến thì không phải quét sai.
                if (!e.getMessage().contains("planned trip")) alerts.report(p.getName(), code, type.name(), e.getMessage());
                throw e;
            }
        });
    }
}