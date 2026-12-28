package com.example.logistics.order.controller;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.common.util.Forms;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.order.service.OrderCreationService;
import com.example.logistics.order.service.OrderImportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;
import java.util.stream.Collectors;

/** SND-2: tạo, gửi và import đơn. */
@Controller
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderCreationController {
    private final OrderCreationService service;
    private final OrderImportService imports;
    private final SenderOrders senderOrders;
    private final OrderFormPage page;

    @InitBinder("form")
    void trim(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping("/new")
    public String createForm(Principal p, Model model) {
        return page.blank(model, p);
    }

    @PostMapping
    public String create(Principal p, @Valid @ModelAttribute("form") OrderForm form, BindingResult errors,
                         @RequestParam(defaultValue = "false") boolean send, Model model, RedirectAttributes ra) {
        if (errors.hasErrors()) {
            model.addAttribute("error", "The order was not saved. Check the highlighted fields.");
            return page.show(model, p, form, null);
        }
        List<OrderCreationService.Saved> all;
        try {
            all = service.saveAll(p.getName(), form, send);
        } catch (ApiException | IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("error", e.getMessage()); // hiện lại form, giữ dữ liệu đã nhập
            return page.show(model, p, form, null);
        }
        if (all.size() == 1) {
            ra.addFlashAttribute("ok", send ? "Order sent to KARGO." : "Order saved.");
            String problem = all.get(0).pricingProblem();
            if (problem != null) ra.addFlashAttribute("warning", "This draft cannot be sent yet. " + problem);
            return "redirect:/orders/" + all.get(0).waybillNo();
        }
        ra.addFlashAttribute("ok", all.size() + (send ? " orders sent to KARGO: " : " orders saved: ")
                + all.stream().map(OrderCreationService.Saved::waybillNo).collect(Collectors.joining(", ")) + ".");
        String problems = all.stream().filter(s -> s.pricingProblem() != null)
                .map(s -> s.waybillNo() + ": " + s.pricingProblem()).collect(Collectors.joining(" "));
        if (!problems.isEmpty()) ra.addFlashAttribute("warning", "Some drafts cannot be sent yet. " + problems);
        return "redirect:/orders";
    }

    @PostMapping("/{waybillNo}/send")
    public String send(Principal p, @PathVariable String waybillNo, RedirectAttributes ra) {
        return Forms.submit(ra, "/orders/" + senderOrders.own(p, waybillNo).getWaybillNo(),
                () -> service.send(p.getName(), waybillNo));
    }

    @GetMapping("/import")
    public String importForm() {
        return "sender/pages/order-import";
    }

    // hiện kết quả ngay, không redirect: danh sách lỗi có thể dài nên không đưa vào session qua flash
    @PostMapping("/import")
    public String importFile(Principal p, @RequestParam MultipartFile file, Model model) {
        try {
            model.addAttribute("result", imports.run(p.getName(), file));
        } catch (IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("error", e.getMessage());
        }
        return "sender/pages/order-import";
    }

    @GetMapping("/import/template")
    public ResponseEntity<byte[]> template() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"kargo-orders-template.xlsx\"")
                .body(imports.template());
    }
}
