package com.example.logistics.sender.controller;

import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.service.ChangeRequestService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.ChangeRequest;
import com.example.logistics.entities.Customer;
import com.example.logistics.sender.service.SenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.Map;

/** Phía Sender. */
@Controller
@RequiredArgsConstructor
public class AccountChangeController {
    private static final String PAGE = "/sender/account-changes";
    private final ChangeRequestService service;
    private final ChangeRequestRepository requests;
    private final SenderService senders;

    public record Row(ChangeRequest request, Map<String, String> fields) {}

    @GetMapping(PAGE)
    public String page(Principal principal, Model model) {
        Customer sender = senders.current(principal.getName());
        model.addAttribute("sender", sender);
        model.addAttribute("payoutOnHold", service.isPayoutOnHold(sender.getId()));
        model.addAttribute("rows", requests.findByCustomerIdOrderByIdDesc(sender.getId()).stream()
                .map(r -> new Row(r, service.read(r).fields())).toList());
        return "sender/pages/account-changes";
    }

    @PostMapping(PAGE)
    public String submit(Principal principal, @RequestParam String type, @RequestParam Map<String, String> input,
                         @RequestParam MultipartFile file, RedirectAttributes ra) {
        return Forms.submit(ra, PAGE, () -> service.submit(principal.getName(), type, input, file));
    }
}
