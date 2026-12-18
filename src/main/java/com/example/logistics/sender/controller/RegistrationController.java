package com.example.logistics.sender.controller;

import com.example.logistics.sender.service.RegistrationService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** SND-1: trang đăng ký công khai. */
@Controller
@RequiredArgsConstructor
public class RegistrationController {
    static final int LIMIT_PER_HOUR = 5;
    private final RegistrationService service;
    // shortcut: đếm trong bộ nhớ, mất khi restart và không chia sẻ giữa nhiều instance; đổi sang Redis khi scale
    private final Map<String, Window> hits = new ConcurrentHashMap<>();

    record Window(Instant start, int count) {}

    @GetMapping("/register")
    public String form() {
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(@RequestParam String name, @RequestParam String email, @RequestParam String phone,
                           @RequestParam String password, @RequestParam String confirm,
                           HttpServletRequest request, Model model) {
        if (tooMany(request)) return fail(model, "Too many attempts. Try again in an hour.", name, email, phone);
        try {
            service.register(name, email, phone, password, confirm);
        } catch (IllegalArgumentException e) {
            return fail(model, e.getMessage(), name, email, phone);
        } catch (DataIntegrityViolationException e) { // hai người đăng ký cùng email cùng lúc
            return fail(model, "This email is already registered.", name, email, phone);
        }
        model.addAttribute("email", email.trim());
        return "auth/check-email";
    }

    @GetMapping("/register/resend")
    public String resendForm() {
        return "auth/check-email";
    }

    @PostMapping("/register/resend")
    public String resend(@RequestParam String email, HttpServletRequest request, Model model) {
        if (!tooMany(request)) service.resend(email);
        model.addAttribute("email", email.trim());
        model.addAttribute("resent", true); // luôn báo đã gửi, không lộ email có tồn tại không
        return "auth/check-email";
    }

    @GetMapping("/register/verify")
    public String verify(@RequestParam(required = false) String token) {
        return service.verify(token) ? "redirect:/login?verified" : "redirect:/register/resend?expired";
    }

    private String fail(Model model, String error, String name, String email, String phone) {
        model.addAttribute("error", error);
        model.addAttribute("name", name);
        model.addAttribute("email", email);
        model.addAttribute("phone", phone);
        return "auth/register";
    }

    private boolean tooMany(HttpServletRequest request) {
        Instant now = Instant.now();
        if (hits.size() > 10_000) hits.clear(); // chặn map phình vô hạn
        Window w = hits.compute(request.getRemoteAddr(), (ip, old) ->
                old == null || old.start().plus(Duration.ofHours(1)).isBefore(now)
                        ? new Window(now, 1) : new Window(old.start(), old.count() + 1));
        return w.count() > LIMIT_PER_HOUR;
    }
}
