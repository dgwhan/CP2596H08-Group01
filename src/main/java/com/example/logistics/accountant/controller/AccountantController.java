package com.example.logistics.accountant.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AccountantController {

    @GetMapping("/finance")
    public String overview() {
        return "accountant/pages/overview";
    }

    @GetMapping("/cod")
    public String cod() {
        return "accountant/cod";
    }

    @GetMapping("/receivables")
    public String receivables() {
        return "accountant/receivables";
    }

    @GetMapping("/payroll")
    public String payroll() {
        return "accountant/payroll";
    }

    @GetMapping("/bank-verifications")
    public String bankVerifications() {
        return "accountant/bank-verifications";
    }
}
