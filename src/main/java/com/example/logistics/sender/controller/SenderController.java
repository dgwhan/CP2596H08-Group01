package com.example.logistics.sender.controller;

import com.example.logistics.common.audit.AuditLogRepository;
import com.example.logistics.common.util.Forms;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.sender.repository.ContractAppendixRepository;
import com.example.logistics.sender.repository.PriceRateRepository;
import com.example.logistics.entities.ContractAppendix;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.PickupAddress;
import com.example.logistics.entities.PricingZone;
import com.example.logistics.entities.enums.AppendixStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.sender.dto.RateGrid;
import com.example.logistics.sender.dto.SurchargeLine;
import com.example.logistics.sender.repository.PickupAddressRepository;
import com.example.logistics.sender.service.SenderDashboardService;
import com.example.logistics.sender.service.SenderDashboardService.Period;
import com.example.logistics.sender.service.SenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Controller
@RequestMapping("/sender")
@RequiredArgsConstructor
public class SenderController {
    private final SenderService senders;
    private final SenderDashboardService dashboards;
    private final ContractAppendixRepository appendices;
    private final PriceRateRepository rates;
    private final SurchargeRepository surcharges;
    private final AuditLogRepository audits;
    private final PickupAddressRepository addresses;

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    public record History(String at, String action, String before, String after) {}

    /** SND-D. Kỳ không hợp lệ thì báo lỗi và quay về 30 ngày gần nhất. */
    @GetMapping
    public String overview(Principal principal,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                           @RequestParam(defaultValue = "0") int page, Model model) {
        Period period;
        try {
            period = Period.of(from, to);
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            period = Period.of(null, null);
        }
        model.addAttribute("d", dashboards.dashboard(principal.getName(), period));
        model.addAttribute("orders", dashboards.orders(principal.getName(), period, page));
        Customer sender = senders.current(principal.getName());
        model.addAttribute("sender", sender);
        model.addAttribute("canOrder", SenderService.canCreateOrder(sender));
        model.addAttribute("hasPrices", senders.priceTable(sender, LocalDate.now()).isPresent());
        return "sender/pages/overview";
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(Principal principal,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Period period;
        try {
            period = Period.of(from, to);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"kargo-orders-" + from + "-" + to + ".xlsx\"")
                .body(dashboards.export(principal.getName(), period));
    }

    @GetMapping("/profile")
    public String profile(Principal principal, Model model) {
        Customer sender = senders.current(principal.getName());
        model.addAttribute("sender", sender);
        model.addAttribute("history", audits
                .findTop20ByEntityTypeAndEntityIdOrderByIdDesc("CUSTOMER", sender.getId()).stream()
                .map(a -> new History(TIME.format(a.getCreatedAt()), a.getAction(), a.getOldValue(), a.getNewValue()))
                .toList());
        return "sender/pages/profile";
    }

    @PostMapping("/profile")
    public String update(Principal principal, @RequestParam(required = false) String contactName,
                         @RequestParam String phone, @RequestParam String email, RedirectAttributes ra) {
        return Forms.submit(ra, "/sender/profile",
                () -> senders.updateContact(principal.getName(), contactName, phone, email));
    }

    @PostMapping("/bank-account")
    public String updateBankAccount(Principal principal, @RequestParam String bankName,
                                    @RequestParam String accountNumber, @RequestParam String accountHolder,
                                    RedirectAttributes ra) {
        return Forms.submit(ra, "/sender/profile",
                () -> senders.updateBankAccount(principal.getName(), bankName, accountNumber, accountHolder));
    }

    /** {@code from}: vùng lấy hàng, bỏ trống thì theo địa chỉ lấy hàng mặc định. */
    @GetMapping("/contract")
    public String contract(Principal principal, @RequestParam(required = false) Long from,
                           @RequestParam(defaultValue = "STANDARD") ServiceType service, Model model) {
        Customer sender = senders.current(principal.getName());
        LocalDate today = LocalDate.now();
        model.addAttribute("contract", sender.getContract());
        boolean running = SenderService.hasRunningContract(sender, today);
        model.addAttribute("running", running);
        // phụ lục nháp là tài liệu nội bộ, Sender không được thấy
        var visible = sender.getContract() == null ? List.<ContractAppendix>of()
                : appendices.findByContractIdAndStatusNotOrderByEffectiveFromDesc(
                        sender.getContract().getId(), AppendixStatus.DRAFT);
        var inEffect = visible.stream().filter(a -> running && SenderService.inEffect(a, today)).toList();
        model.addAttribute("inEffect", inEffect);
        model.addAttribute("otherAppendices", visible.stream().filter(a -> !inEffect.contains(a)).toList());
        var table = senders.priceTable(sender, today).orElse(null);
        model.addAttribute("table", table);
        if (table != null) {
            var all = rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(table.getId());
            Map<Long, String> zones = new LinkedHashMap<>();
            all.forEach(r -> zones.put(r.getFromZone().getId(), r.getFromZone().getName()));
            Long zoneId = zones.containsKey(from) ? from : defaultZone(sender.getId(), zones.keySet());
            model.addAttribute("zones", zones);
            model.addAttribute("zoneId", zoneId);
            model.addAttribute("service", service);
            model.addAttribute("services", ServiceType.values());
            model.addAttribute("grid", RateGrid.of(all, zoneId, service));
            model.addAttribute("surcharges", surcharges.findByPriceTableIdAndIsActiveTrueOrderByCode(table.getId())
                    .stream().map(SurchargeLine::of).toList());
        }
        return "sender/pages/contract";
    }

    private Long defaultZone(Long customerId, Set<Long> priced) {
        return addresses.findByCustomerIdOrderByIsDefaultDescIdAsc(customerId).stream()
                .filter(PickupAddress::isDefault).map(a -> a.getWard().getZone())
                .filter(Objects::nonNull).map(PricingZone::getId).filter(priced::contains).findFirst()
                .orElseGet(() -> priced.stream().findFirst().orElse(null));
    }
}
