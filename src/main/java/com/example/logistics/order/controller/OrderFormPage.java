package com.example.logistics.order.controller;

import com.example.logistics.entities.Customer;
import com.example.logistics.entities.PickupAddress;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.entities.enums.PickupSlot;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.location.ProvinceRepository;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.sender.repository.PickupAddressRepository;
import com.example.logistics.sender.service.SenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.security.Principal;
import java.util.List;

/** Dữ liệu cho trang form đơn, dùng chung cho tạo, sửa và thay đổi. */
@Component
@RequiredArgsConstructor
class OrderFormPage {
    private final SenderService senders;
    private final PickupAddressRepository addresses;
    private final ProvinceRepository provinces;
    private final WardCatalogRepository wards;

    /** {@code existing} null là tạo mới. */
    String show(Model model, Principal p, OrderForm form, ShipmentOrder existing) {
        Customer sender = senders.current(p.getName());
        model.addAttribute("form", form);
        model.addAttribute("existing", existing);
        model.addAttribute("savedAddresses", savedAddresses(sender));
        model.addAttribute("goodsTypes", GoodsType.values());
        model.addAttribute("maxOrders", OrderForm.MAX_ORDERS);
        model.addAttribute("slots", PickupSlot.values());
        model.addAttribute("services", ServiceType.values());
        wardOptions(model, "pickup", form.getPickupWardCode());
        deliveryWards(model, form.getDeliveryWardCode());
        return "sender/pages/order-form";
    }

    /** Danh mục cho ô chọn nơi giao, dùng cả ở trang đổi người nhận. */
    void deliveryWards(Model model, String code) {
        model.addAttribute("provinces", provinces.findAllByOrderByName());
        wardOptions(model, "delivery", code);
    }

    /** Form trống, điền sẵn người gửi và địa chỉ lấy hàng mặc định. */
    String blank(Model model, Principal p) {
        Customer sender = senders.current(p.getName());
        PickupAddress address = savedAddresses(sender).stream()
                .filter(PickupAddress::isDefault).findFirst().orElse(null);
        return show(model, p, OrderForm.blank(sender, address), null);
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
}
