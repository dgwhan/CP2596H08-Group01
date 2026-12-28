package com.example.logistics.order.controller;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.common.util.Forms;
import com.example.logistics.complaint.service.ComplaintService;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.PickupAddress;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.PickupSlot;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.location.ProvinceRepository;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.order.dto.OrderStep;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.order.service.OrderImportService;
import com.example.logistics.order.service.OrderLabelWriter;
import com.example.logistics.order.service.OrderService;
import com.example.logistics.sender.repository.OrderChangeRequestRepository;
import com.example.logistics.sender.repository.PickupAddressRepository;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** SND-2 và SND-3, phía Sender. */
@Controller
@RequestMapping("/orders")
@RequiredArgsConstructor
public class SenderOrderController {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    // chỉ in nhãn sau khi Dispatcher xác nhận
    private static final Set<OrderStatus> NO_LABEL = EnumSet.of(
            OrderStatus.DRAFT, OrderStatus.PENDING, OrderStatus.REJECTED, OrderStatus.CANCELLED);

    private final OrderService service;
    private final OrderImportService imports;
    private final OrderLabelWriter labels;
    private final ShipmentOrderRepository orders;
    private final OrderItemRepository items;
    private final OrderFeeLineRepository fees;
    private final OrderStatusHistoryRepository history;
    private final OrderChangeRequestRepository changes;
    private final ComplaintService complaints;
    private final SenderService senders;
    private final PickupAddressRepository addresses;
    private final ProvinceRepository provinces;
    private final WardCatalogRepository wards;

    public record ChangeLog(LocalDateTime at, String reason, Map<String, Object> detail, BigDecimal feeDiff) {}

    @InitBinder("form")
    void trim(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(Principal p, @RequestParam(required = false) OrderStatus status,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        Long customerId = customerId(p);
        var request = PageRequest.of(Math.max(page, 0), 20, Sort.by("id").descending());
        model.addAttribute("orders", status == null ? orders.findByCustomerId(customerId, request)
                : orders.findByCustomerIdAndStatus(customerId, status, request));
        model.addAttribute("status", status);
        model.addAttribute("statuses", OrderStatus.values());
        return "sender/pages/order-list";
    }

    /** Ô tìm mã vận đơn trên header. */
    @GetMapping("/search")
    public String search(Principal p, @RequestParam(defaultValue = "") String code, RedirectAttributes ra) {
        var found = orders.findByWaybillNoAndCustomerId(code.trim().toUpperCase(Locale.ROOT), customerId(p));
        if (found.isPresent()) return "redirect:/orders/" + found.get().getWaybillNo();
        ra.addFlashAttribute("error", "You have no order with this waybill number.");
        return "redirect:/orders";
    }

    @GetMapping("/new")
    public String createForm(Principal p, Model model) {
        Customer sender = senders.current(p.getName());
        PickupAddress address = savedAddresses(sender).stream()
                .filter(PickupAddress::isDefault).findFirst().orElse(null);
        return form(model, sender, OrderForm.blank(sender, address), null);
    }

    @GetMapping("/{waybillNo}/edit")
    public String editForm(Principal p, @PathVariable String waybillNo, Model model) {
        ShipmentOrder o = own(p, waybillNo);
        if (!OrderService.isEditable(o)) return "redirect:/orders/" + o.getWaybillNo();
        return form(model, senders.current(p.getName()), OrderForm.of(o, item(o)), o);
    }

    @PostMapping
    public String create(Principal p, @Valid @ModelAttribute("form") OrderForm form, BindingResult errors,
                         @RequestParam(defaultValue = "false") boolean send, Model model, RedirectAttributes ra) {
        return save(p, null, form, errors, send, model, ra);
    }

    @PostMapping("/{waybillNo}")
    public String update(Principal p, @PathVariable String waybillNo, @Valid @ModelAttribute("form") OrderForm form,
                         BindingResult errors, @RequestParam(defaultValue = "false") boolean send,
                         Model model, RedirectAttributes ra) {
        return save(p, own(p, waybillNo), form, errors, send, model, ra);
    }

    private String save(Principal p, ShipmentOrder existing, OrderForm form, BindingResult errors, boolean send,
                        Model model, RedirectAttributes ra) {
        if (errors.hasErrors()) {
            model.addAttribute("error", "The order was not saved. Check the highlighted fields.");
        } else {
            try {
                var saved = service.save(p.getName(), existing == null ? null : existing.getWaybillNo(), form, send);
                ra.addFlashAttribute("ok", send ? "Order sent to KARGO." : "Order saved.");
                if (saved.pricingProblem() != null) {
                    ra.addFlashAttribute("warning", "This draft cannot be sent yet. " + saved.pricingProblem());
                }
                return "redirect:/orders/" + saved.waybillNo();
            } catch (ApiException | IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("error", e.getMessage()); // hiện lại form, giữ dữ liệu đã nhập
            }
        }
        return form(model, senders.current(p.getName()), form, existing);
    }

    @GetMapping("/{waybillNo}")
    public String detail(Principal p, @PathVariable String waybillNo, Model model) {
        ShipmentOrder o = own(p, waybillNo);
        OrderItem item = item(o);
        model.addAttribute("order", o);
        model.addAttribute("item", item);
        model.addAttribute("goodsLabel", GoodsType.valueOf(item.getItemType()).getLabel());
        model.addAttribute("fees", fees.findByOrderIdOrderById(o.getId()));
        model.addAttribute("steps", history.findByOrderIdOrderByIdDesc(o.getId()).stream()
                .map(OrderStep::of).toList());
        model.addAttribute("changes", changes.findByOrderIdAndStatusOrderByIdDesc(o.getId(), RequestStatus.APPROVED)
                .stream().map(c -> new ChangeLog(LocalDateTime.ofInstant(c.getCreatedAt(), VN), c.getReason(),
                        c.getChangeDetail(), c.getFeeDiff()))
                .toList());
        model.addAttribute("editable", OrderService.isEditable(o));
        model.addAttribute("changeable", service.isChangeable(o));
        model.addAttribute("complainable", complaints.problem(o) == null);
        model.addAttribute("printable", !NO_LABEL.contains(o.getStatus()));
        return "sender/pages/order-detail";
    }

    @PostMapping("/{waybillNo}/send")
    public String send(Principal p, @PathVariable String waybillNo, RedirectAttributes ra) {
        return Forms.submit(ra, "/orders/" + own(p, waybillNo).getWaybillNo(),
                () -> service.send(p.getName(), waybillNo));
    }

    @PostMapping("/{waybillNo}/cancel")
    public String cancel(Principal p, @PathVariable String waybillNo, @RequestParam String reason,
                         RedirectAttributes ra) {
        return Forms.submit(ra, "/orders/" + own(p, waybillNo).getWaybillNo(),
                () -> service.cancel(p.getName(), waybillNo, reason));
    }

    @GetMapping("/{waybillNo}/change")
    public String changeForm(Principal p, @PathVariable String waybillNo, Model model) {
        ShipmentOrder o = own(p, waybillNo);
        if (!service.isChangeable(o)) return "redirect:/orders/" + o.getWaybillNo();
        return changeForm(p, OrderForm.of(o, item(o)), o, model);
    }

    /** Xem bảng so sánh phí. {@code edit}: từ bảng so sánh quay lại sửa tiếp, giữ dữ liệu đã nhập. */
    @PostMapping("/{waybillNo}/change")
    public String previewChange(Principal p, @PathVariable String waybillNo,
                                @Valid @ModelAttribute("form") OrderForm form, BindingResult errors,
                                @RequestParam(defaultValue = "false") boolean edit, Model model) {
        ShipmentOrder o = own(p, waybillNo);
        if (edit) return changeForm(p, form, o, model);
        return review(p, form, errors, o, model);
    }

    @PostMapping("/{waybillNo}/change/confirm")
    public String confirmChange(Principal p, @PathVariable String waybillNo,
                                @Valid @ModelAttribute("form") OrderForm form, BindingResult errors,
                                @RequestParam(defaultValue = "") String reason, Model model, RedirectAttributes ra) {
        ShipmentOrder o = own(p, waybillNo);
        if (!errors.hasErrors()) {
            try {
                service.change(p.getName(), o.getWaybillNo(), form, reason);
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
                model.addAttribute("preview", service.previewChange(p.getName(), o.getWaybillNo(), form));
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
        return form(model, senders.current(p.getName()), form, o);
    }

    @GetMapping("/{waybillNo}/label")
    public ResponseEntity<byte[]> label(Principal p, @PathVariable String waybillNo) {
        ShipmentOrder o = own(p, waybillNo);
        if (NO_LABEL.contains(o.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + o.getWaybillNo() + ".pdf\"")
                .body(labels.write(o, item(o)));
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

    private String form(Model model, Customer sender, OrderForm form, ShipmentOrder existing) {
        model.addAttribute("form", form);
        model.addAttribute("existing", existing);
        model.addAttribute("provinces", provinces.findAllByOrderByName());
        model.addAttribute("savedAddresses", savedAddresses(sender));
        model.addAttribute("goodsTypes", GoodsType.values());
        model.addAttribute("slots", PickupSlot.values());
        model.addAttribute("services", ServiceType.values());
        wardOptions(model, "pickup", form.getPickupWardCode());
        wardOptions(model, "delivery", form.getDeliveryWardCode());
        return "sender/pages/order-form";
    }

    private void wardOptions(Model model, String side, String code) {
        Long provinceId = code == null ? null : wards.findByCodeIgnoreCaseAndIsActiveTrue(code)
                .map(w -> w.getProvince().getId()).orElse(null);
        model.addAttribute(side + "ProvinceId", provinceId);
        model.addAttribute(side + "Wards",
                provinceId == null ? List.of() : wards.findByProvinceIdAndIsActiveTrueOrderByName(provinceId));
    }

    private List<PickupAddress> savedAddresses(Customer sender) {
        return addresses.findByCustomerIdOrderByIsDefaultDescIdAsc(sender.getId()).stream()
                .filter(PickupAddress::isActive).toList();
    }

    private Long customerId(Principal p) {
        return senders.current(p.getName()).getId();
    }

    private ShipmentOrder own(Principal p, String waybillNo) {
        return orders.findByWaybillNoAndCustomerId(waybillNo, customerId(p))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private OrderItem item(ShipmentOrder o) {
        return items.findFirstByOrderIdOrderById(o.getId()).orElseThrow();
    }
}
