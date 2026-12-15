package com.example.logistics.sender.controller;

import com.example.logistics.common.audit.AuditLogRepository;
import com.example.logistics.common.util.Forms;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.sender.repository.ContractAppendixRepository;
import com.example.logistics.sender.repository.PriceRateRepository;
import com.example.logistics.entities.ContractAppendix;
import com.example.logistics.entities.SenderAccount;
import com.example.logistics.entities.enums.AppendixStatus;
import com.example.logistics.sender.service.SenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Controller
@RequestMapping("/sender")
@RequiredArgsConstructor
public class SenderController {
    private final SenderService senders;
    private final ContractAppendixRepository appendices;
    private final PriceRateRepository rates;
    private final SurchargeRepository surcharges;
    private final AuditLogRepository audits;

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    public record History(String at, String action, String before, String after) {}

    @GetMapping
    public String overview(Principal principal, Model model) {
        SenderAccount sender = senders.current(principal.getName());
        model.addAttribute("sender", sender);
        model.addAttribute("canOrder", SenderService.canCreateOrder(sender));
        model.addAttribute("hasPrices", senders.priceTable(sender, LocalDate.now()).isPresent());
        return "sender/overview";
    }

    @GetMapping("/profile")
    public String profile(Principal principal, Model model) {
        SenderAccount sender = senders.current(principal.getName());
        model.addAttribute("sender", sender);
        model.addAttribute("history", audits
                .findTop20ByEntityTypeAndEntityIdOrderByIdDesc("CUSTOMER", sender.getCustomer().getId()).stream()
                .map(a -> new History(TIME.format(a.getCreatedAt()), a.getAction(), a.getOldValue(), a.getNewValue()))
                .toList());
        return "sender/profile";
    }

    @PostMapping("/profile")
    public String update(Principal principal, @RequestParam(required = false) String contactName,
                         @RequestParam String phone, @RequestParam String email, RedirectAttributes ra) {
        return Forms.submit(ra, "/sender/profile",
                () -> senders.updateContact(principal.getName(), contactName, phone, email));
    }

    @GetMapping("/contract")
    public String contract(Principal principal, Model model) {
        SenderAccount sender = senders.current(principal.getName());
        LocalDate today = LocalDate.now();
        model.addAttribute("contract", sender.getContract());
        boolean running = SenderService.hasRunningContract(sender, today);
        model.addAttribute("running", running);
        model.addAttribute("ownPrices", running && sender.getContract().getPriceTable() != null);
        // phụ lục nháp là tài liệu nội bộ, Sender không được thấy
        var visible = sender.getContract() == null ? List.<ContractAppendix>of()
                : appendices.findByContractIdAndStatusNotOrderByEffectiveFromDesc(
                        sender.getContract().getId(), AppendixStatus.DRAFT);
        var inEffect = visible.stream().filter(a -> running && SenderService.inEffect(a, today)).toList();
        model.addAttribute("inEffect", inEffect);
        model.addAttribute("otherAppendices", visible.stream().filter(a -> !inEffect.contains(a)).toList());
        var table = senders.priceTable(sender, today).orElse(null);
        model.addAttribute("table", table);
        model.addAttribute("rates", table == null ? List.of()
                : rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(table.getId()));
        model.addAttribute("surcharges", table == null ? List.of()
                : surcharges.findByPriceTableIdAndIsActiveTrueOrderByCode(table.getId()));
        return "sender/contract";
    }
}
