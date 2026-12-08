package com.example.logistics.auth.controller;

import com.example.logistics.auth.service.PasswordService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.security.Principal;

@Controller
@RequiredArgsConstructor
public class PasswordController {
    private final PasswordService passwords;

    @GetMapping("/password/change")
    public String form() {
        return "auth/change-password";
    }

    @PostMapping("/password/change")
    public String change(@RequestParam String current, @RequestParam String next, @RequestParam String confirm,
                         Principal principal, HttpServletRequest request, Model model) throws ServletException {
        try {
            passwords.change(principal.getName(), current, next, confirm);
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return "auth/change-password";
        }
        request.logout(); // đăng nhập lại để nhận role thật
        return "redirect:/login?logout";
    }
}
