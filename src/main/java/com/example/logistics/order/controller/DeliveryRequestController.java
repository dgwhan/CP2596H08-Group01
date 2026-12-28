package com.example.logistics.order.controller;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.order.dto.RecipientForm;
import com.example.logistics.order.service.DeliveryRequestService;
import com.example.logistics.order.service.OrderChangeService.ChangePreview;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;

/** Sender xử lý đơn KARGO đang giữ, nhất là sau khi giao thất bại: giao lại, sửa người nhận, hoàn sớm (SND-3, EXE-4). */
@Controller
@RequestMapping("/orders/{waybillNo}")
@RequiredArgsConstructor
public class DeliveryRequestController {
    private final DeliveryRequestService service;
    private final SenderOrders senderOrders;
    private final OrderFormPage page;

    @InitBinder("form")
    void trim(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @PostMapping("/redeliver")
    public String redeliver(Principal p, @PathVariable String waybillNo,
                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                            @RequestParam(required = false) String note, RedirectAttributes ra) {
        return submit(p, waybillNo, ra, () -> service.redeliver(p.getName(), waybillNo, from, note));
    }

    @PostMapping("/return")
    public String returnEarly(Principal p, @PathVariable String waybillNo, @RequestParam String reason, RedirectAttributes ra) {
        return submit(p, waybillNo, ra, () -> service.returnEarly(p.getName(), waybillNo, reason));
    }

    @PostMapping("/withdraw-request")
    public String withdraw(Principal p, @PathVariable String waybillNo, RedirectAttributes ra) {
        return submit(p, waybillNo, ra, () -> service.withdraw(p.getName(), waybillNo));
    }

    @GetMapping("/recipient")
    public String form(Principal p, @PathVariable String waybillNo, Model model) {
        ShipmentOrder o = senderOrders.own(p, waybillNo);
        if (!service.canRequest(o)) return "redirect:/orders/" + o.getWaybillNo();
        return show(RecipientForm.of(o), o, model);
    }

    /** Lần đầu cho xem phí mới; gửi khi Sender đã thấy đúng phí đó. */
    @PostMapping("/recipient")
    public String send(Principal p, @PathVariable String waybillNo, @Valid @ModelAttribute("form") RecipientForm form,
                       BindingResult errors, Model model, RedirectAttributes ra) {
        ShipmentOrder o = senderOrders.own(p, waybillNo);
        if (errors.hasErrors()) {
            model.addAttribute("error", "Check the highlighted fields.");
            return show(form, o, model);
        }
        try {
            ChangePreview preview = service.previewRecipient(p.getName(), o.getWaybillNo(), form);
            if (form.getSeenFee() != null && form.getSeenFee().compareTo(preview.newTotal()) == 0) {
                service.changeRecipient(p.getName(), o.getWaybillNo(), form);
                ra.addFlashAttribute("ok", "Request sent. KARGO will review it before the next delivery.");
                return "redirect:/orders/" + o.getWaybillNo();
            }
            model.addAttribute("preview", preview);
        } catch (ApiException | IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("error", e.getMessage());
        }
        return show(form, o, model);
    }

    private String show(RecipientForm form, ShipmentOrder o, Model model) {
        model.addAttribute("form", form);
        model.addAttribute("order", o);
        page.deliveryWards(model, form.getDeliveryWardCode());
        return "sender/pages/recipient-change";
    }

    private String submit(Principal p, String waybillNo, RedirectAttributes ra, Runnable action) {
        return Forms.submit(ra, "/orders/" + senderOrders.own(p, waybillNo).getWaybillNo(), action);
    }
}
