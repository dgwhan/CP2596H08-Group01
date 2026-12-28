package com.example.logistics.sender.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.PickupAddress;
import com.example.logistics.location.ProvinceRepository;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.sender.repository.PickupAddressRepository;
import com.example.logistics.sender.service.PickupAddressService;
import com.example.logistics.sender.service.SenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;

@Controller
@RequestMapping("/sender")
@RequiredArgsConstructor
public class PickupAddressController {
    private static final String LIST = "/sender/addresses";
    private final PickupAddressService service;
    private final PickupAddressRepository addresses;
    private final SenderService senders;
    private final ProvinceRepository provinces;
    private final WardCatalogRepository wards;

    record WardOption(Long id, String code, String name) {}

    @GetMapping("/addresses")
    public String list(Principal principal, @RequestParam(required = false) Long edit, Model model) {
        Long customerId = senders.current(principal.getName()).getId();
        var list = addresses.findByCustomerIdOrderByIsDefaultDescIdAsc(customerId);
        model.addAttribute("addresses", list);
        model.addAttribute("outside", list.stream().filter(a -> !addresses.isServed(a.getWard().getId()))
                .map(PickupAddress::getId).toList());
        model.addAttribute("provinces", provinces.findAllByOrderByName());
        var editing = edit == null ? null : addresses.findByIdAndCustomerId(edit, customerId).orElse(null);
        model.addAttribute("editing", editing);
        model.addAttribute("wards", editing == null ? List.of()
                : wardsOf(editing.getWard().getProvince().getId()));
        return "sender/pages/addresses";
    }

    @GetMapping("/wards")
    @ResponseBody
    public List<WardOption> wardsOf(@RequestParam Long provinceId) {
        return wards.findByProvinceIdAndIsActiveTrueOrderByName(provinceId).stream()
                .map(w -> new WardOption(w.getId(), w.getCode(), w.getName())).toList();
    }

    @PostMapping("/addresses")
    public String save(Principal principal, @RequestParam(required = false) Long id, @RequestParam Long wardId,
                       @RequestParam String contactName, @RequestParam String contactPhone,
                       @RequestParam String addressLine, RedirectAttributes ra) {
        return Forms.submit(ra, LIST, () -> {
            if (!service.save(principal.getName(), id, wardId, contactName, contactPhone, addressLine)) {
                ra.addFlashAttribute("warning",
                        "This ward is outside the service area, so the address cannot be your default.");
            }
        });
    }

    @PostMapping("/addresses/{id}/default")
    public String makeDefault(Principal principal, @PathVariable Long id, RedirectAttributes ra) {
        return Forms.submit(ra, LIST, () -> service.makeDefault(principal.getName(), id));
    }

    @PostMapping("/addresses/{id}/active")
    public String setActive(Principal principal, @PathVariable Long id, @RequestParam boolean value,
                            RedirectAttributes ra) {
        return Forms.submit(ra, LIST, () -> service.setActive(principal.getName(), id, value));
    }
}
