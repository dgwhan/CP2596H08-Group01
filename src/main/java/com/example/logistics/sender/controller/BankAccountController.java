package com.example.logistics.sender.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.BankAccount;
import com.example.logistics.entities.ChangeRequest;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.sender.repository.BankAccountRepository;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.service.ChangeRequestService;
import com.example.logistics.sender.service.SenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.Map;

/** Tài khoản nhận COD của Sender. Thêm, sửa hay đổi mặc định đều là yêu cầu chờ Accountant duyệt. */
@Controller
@RequestMapping(BankAccountController.PAGE)
@RequiredArgsConstructor
public class BankAccountController {
    static final String PAGE = "/sender/bank-accounts";
    private final BankAccountRepository accounts;
    private final ChangeRequestRepository requests;
    private final ChangeRequestService service;
    private final SenderService senders;

    @GetMapping
    public String page(Principal p, Model model) {
        Customer sender = senders.current(p.getName());
        ChangeRequest last = requests.findFirstByCustomerIdAndEntityTypeOrderByIdDesc(
                sender.getId(), ChangeRequestService.BANK).orElse(null);
        boolean waiting = last != null && last.getStatus() == ChangeRequestStatus.PENDING;
        model.addAttribute("accounts", accounts.findByCustomerIdOrderByIsDefaultDescEffectiveFromDescIdDesc(sender.getId()));
        model.addAttribute("waiting", waiting ? service.read(last).fields() : null);
        model.addAttribute("rejected", last != null && last.getStatus() == ChangeRequestStatus.REJECTED ? last : null);
        model.addAttribute("contract", sender.getContract());
        model.addAttribute("payoutOnHold", service.isPayoutOnHold(sender.getId()));
        model.addAttribute("blank", new BankAccount());
        return "sender/pages/bank-accounts";
    }

    @PostMapping
    public String submit(Principal p, @RequestParam Map<String, String> input, @RequestParam MultipartFile file,
                         RedirectAttributes ra) {
        return Forms.submit(ra, PAGE, () -> service.submit(p.getName(), ChangeRequestService.BANK, input, file));
    }
}
