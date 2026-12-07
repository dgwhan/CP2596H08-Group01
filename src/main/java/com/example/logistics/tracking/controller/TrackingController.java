package com.example.logistics.tracking.controller;

import com.example.logistics.tracking.service.TrackingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
public class TrackingController {
    private final TrackingService trackingService;

    // Công khai: người nhận tra cứu từ landing page, không cần đăng nhập (permitAll trong SecurityConfig)
    // shortcut: chưa giới hạn số lần tra cứu theo IP (rateLimited); thêm trước khi chạy thật
    @GetMapping("/tracking")
    public String track(@RequestParam(required = false) String code, Model model) {
        model.addAttribute("code", code);
        model.addAttribute("tracking", trackingService.find(code).orElse(null));
        return "tracking/result";
    }
}
