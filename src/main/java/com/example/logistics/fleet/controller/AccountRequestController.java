package com.example.logistics.fleet.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.fleet.service.AccountRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
public class AccountRequestController {
    private final AccountRequestService service;

    @PostMapping("/staff/request-account")
    public String request(@RequestParam Long id, @RequestParam(defaultValue = "/staff") String back,
                          RedirectAttributes ra) {
        String target = "/staff/shippers".equals(back) ? back : "/staff";
        return Forms.submit(ra, target, () -> service.request(id));
    }
}