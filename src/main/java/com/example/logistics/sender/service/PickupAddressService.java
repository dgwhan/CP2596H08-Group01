package com.example.logistics.sender.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.PickupAddress;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.sender.repository.PickupAddressRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PickupAddressService {
    private final PickupAddressRepository addresses;
    private final WardCatalogRepository wards;
    private final SenderService senders;

    /** id == null là thêm mới. Trả về false khi địa chỉ nằm ngoài vùng phục vụ (vẫn lưu, chỉ cảnh báo). */
    @Transactional
    public boolean save(String loginEmail, Long id, Long wardId, String contactName, String contactPhone,
                     String addressLine) {
        PickupAddress a;
        if (id == null) {
            a = new PickupAddress();
            a.setSenderAccount(senders.current(loginEmail));
        } else {
            a = own(loginEmail, id);
        }
        WardCatalog ward = wards.findById(wardId).filter(WardCatalog::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Choose a valid ward."));
        boolean served = addresses.isServed(ward.getId());
        // địa chỉ mặc định không được rời khỏi vùng phục vụ
        if (a.isDefault() && !served) {
            throw new IllegalArgumentException("The default address must be inside the service area.");
        }
        a.setWard(ward);
        a.setContactName(Forms.required(contactName, 150, "Contact name"));
        a.setContactPhone(Forms.phone(contactPhone));
        a.setAddressLine(Forms.required(addressLine, 255, "Street address"));
        addresses.save(a);
        return served;
    }

    @Transactional
    public void makeDefault(String loginEmail, Long id) {
        PickupAddress a = own(loginEmail, id);
        if (!a.isActive()) throw new IllegalStateException("This address is no longer in use.");
        if (!addresses.isServed(a.getWard().getId())) {
            throw new IllegalStateException("This ward is outside the service area and cannot be the default.");
        }
        // bỏ cờ cũ trước vì có unique index một địa chỉ mặc định
        addresses.clearDefault(a.getSenderAccount().getId());
        a.setDefault(true);
    }

    @Transactional
    public void setActive(String loginEmail, Long id, boolean active) {
        PickupAddress a = own(loginEmail, id);
        a.setActive(active);
        if (!active) a.setDefault(false);
    }

    private PickupAddress own(String loginEmail, Long id) {
        return addresses.findByIdAndSenderAccountId(id, senders.current(loginEmail).getId())
                .orElseThrow(() -> new IllegalArgumentException("Address not found."));
    }
}
