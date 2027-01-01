package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.MyPayslip;
import com.example.logistics.accountant.dto.MyPayslipItems;
import com.example.logistics.accountant.service.MyPayslipService;
import com.example.logistics.fleet.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.security.Principal;

@Controller
@RequestMapping("/my/payslips")
@RequiredArgsConstructor
public class MyPayslipController {
    private final MyPayslipService payslips;
    private final DriverRepository staff;

    @GetMapping
    public String list(Principal principal, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("rows", page(principal, page, 20));
        return "trip/my-payslips";
    }

    @GetMapping("/{id}")
    public String detail(Principal principal, @PathVariable Long id,
                         @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "0") int itemPage, Model model) {
        model.addAttribute("slip", one(principal, id));
        model.addAttribute("items", items(principal, id, itemPage, 20));
        model.addAttribute("pageNumber", Math.max(0, page));
        return "trip/my-payslip-detail";
    }

    @GetMapping("/api")
    @ResponseBody
    public MyPayslip.Page apiList(Principal principal, @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return page(principal, page, size);
    }

    @GetMapping("/api/{id}")
    @ResponseBody
    public MyPayslip apiDetail(Principal principal, @PathVariable Long id) {
        return one(principal, id);
    }

    @GetMapping("/api/{id}/items")
    @ResponseBody
    public MyPayslipItems apiItems(Principal principal, @PathVariable Long id,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        return items(principal, id, page, size);
    }

    private MyPayslipItems items(Principal principal, Long id, int page, int size) {
        if (page < 0 || page > 1000000 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pagination.");
        return payslips.items(staffId(principal), id, page, size)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private MyPayslip.Page page(Principal principal, int page, int size) {
        if (page < 0 || page > 1000000 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pagination.");
        }
        return payslips.list(staffId(principal), page, size);
    }

    private MyPayslip one(Principal principal, Long id) {
        return payslips.detail(staffId(principal), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Long staffId(Principal principal) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return staff.findByUserEmail(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)).getId();
    }
}
