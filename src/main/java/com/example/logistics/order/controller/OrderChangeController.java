package com.example.logistics.order.controller;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.order.service.OrderChangeService;
import com.example.logistics.order.service.OrderCreationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

/** Sửa đơn Nháp hoặc Chờ xác nhận (SND-2), đổi hoặc hủy đơn Đã xác nhận (SND-3). */
@Controller
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderChangeController {
    private final OrderCreationService drafts;
    private final OrderChangeService changes;
    private final SenderOrders senderOrders;
    private final OrderFormPage page;

    @InitBinder("form")
    void trim(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping("/{waybillNo}/edit")
    public String editForm(Principal p, @PathVariable String waybillNo, Model model) {
        ShipmentOrder o = senderOrders.own(p, waybillNo);
        if (!o.getStatus().isEditable()) return "redirect:/orders/" + o.getWaybillNo();
        return page.show(model, p, OrderForm.of(o, senderOrders.item(o)), o);
    }

    @PostMapping("/{waybillNo}")
    public String update(Principal p, @PathVariable String waybillNo, @Valid @ModelAttribute("form") OrderForm form,
                         BindingResult errors, @RequestParam(defaultValue = "false") boolean send,
                         Model model, RedirectAttributes ra) {
        ShipmentOrder o = senderOrders.own(p, waybillNo);
        if (errors.hasErrors()) {
            model.addAttribute("error", "The order was not saved. Check the highlighted fields.");
            return page.show(model, p, form, o);
        }
        try {
            var saved = drafts.save(p.getName(), o.getWaybillNo(), form, send);
            ra.addFlashAttribute("ok", send ? "Order sent to KARGO." : "Order saved.");
            if (saved.pricingProblem() != null) {
                ra.addFlashAttribute("warning", "This draft cannot be sent yet. " + saved.pricingProblem());
            }
            return "redirect:/orders/" + saved.waybillNo();
        } catch (ApiException | IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("error", e.getMessage()); // hiện lại form, giữ dữ liệu đã nhập
            return page.show(model, p, form, o);
        }
    }

    @PostMapping("/{waybillNo}/cancel")
    public String cancel(Principal p, @PathVariable String waybillNo, @RequestParam String reason,
                         RedirectAttributes ra) {
        return Forms.submit(ra, "/orders/" + senderOrders.own(p, waybillNo).getWaybillNo(),
                () -> changes.cancel(p.getName(), waybillNo, reason));
    }

    @GetMapping("/{waybillNo}/change")
    public String changeForm(Principal p, @PathVariable String waybillNo, Model model) {
        ShipmentOrder o = senderOrders.own(p, waybillNo);
        if (!changes.isChangeable(o)) return "redirect:/orders/" + o.getWaybillNo();
        return changeForm(p, OrderForm.of(o, senderOrders.item(o)), o, model);
    }

    /** Xem bảng so sánh phí. {@code edit}: từ bảng so sánh quay lại sửa tiếp, giữ dữ liệu đã nhập. */
    @PostMapping("/{waybillNo}/change")
    public String previewChange(Principal p, @PathVariable String waybillNo,
                                @Valid @ModelAttribute("form") OrderForm form, BindingResult errors,
                                @RequestParam(defaultValue = "false") boolean edit, Model model) {
        ShipmentOrder o = senderOrders.own(p, waybillNo);
        if (edit) return changeForm(p, form, o, model);
        return review(p, form, errors, o, model);
    }

    @PostMapping("/{waybillNo}/change/confirm")
    public String confirmChange(Principal p, @PathVariable String waybillNo,
                                @Valid @ModelAttribute("form") OrderForm form, BindingResult errors,
                                @RequestParam(defaultValue = "") String reason, Model model, RedirectAttributes ra) {
        ShipmentOrder o = senderOrders.own(p, waybillNo);
        if (!errors.hasErrors()) {
            try {
                changes.change(p.getName(), o.getWaybillNo(), form, reason);
                ra.addFlashAttribute("ok", "Order changed. The new fee now applies.");
                return "redirect:/orders/" + o.getWaybillNo();
            } catch (ApiException | IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        return review(p, form, errors, o, model);
    }

    private String review(Principal p, OrderForm form, BindingResult errors, ShipmentOrder o, Model model) {
        if (errors.hasErrors()) {
            model.addAttribute("error", "Check the highlighted fields.");
        } else {
            try {
                model.addAttribute("preview", changes.previewChange(p.getName(), o.getWaybillNo(), form));
                model.addAttribute("order", o);
                return "sender/pages/order-change-review";
            } catch (ApiException | IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        return changeForm(p, form, o, model);
    }

    private String changeForm(Principal p, OrderForm form, ShipmentOrder o, Model model) {
        form.keepPickup(o);
        model.addAttribute("change", true);
        return page.show(model, p, form, o);
    }
}
