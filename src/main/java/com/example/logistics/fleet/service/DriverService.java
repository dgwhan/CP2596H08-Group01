package com.example.logistics.fleet.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.FleetHubRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class DriverService {
    private final DriverRepository drivers;
    private final FleetHubRepository hubs;
    private final ResourceHistoryService history;

    /** Không có xóa: tài xế nghỉ việc thì chuyển sang INACTIVE. */
    @Transactional
    public void save(Long id, Long hubId, String employeeCode, String fullName, String phone,
                     String licenseNo, String licenseClass, LocalDate licenseExpiry,
                     StaffStatus status, String statusNote) {
        if (hubId == null) throw new IllegalArgumentException("Choose a valid hub.");
        if (licenseExpiry == null) throw new IllegalArgumentException("License expiry is required.");
        if (status == null) throw new IllegalArgumentException("Status is required.");

        String code = Forms.required(employeeCode, 30, "Employee code").toUpperCase();
        String license = Forms.required(licenseNo, 30, "License number").toUpperCase();

        if (id == null ? drivers.existsByEmployeeCode(code) : drivers.existsByEmployeeCodeAndIdNot(code, id))
            throw new IllegalArgumentException("This employee code already exists.");
        if (id == null ? drivers.existsByLicenseNo(license) : drivers.existsByLicenseNoAndIdNot(license, id))
            throw new IllegalArgumentException("This license number already exists.");

        String validName = Forms.required(fullName, 150, "Full name");
        String validPhone = Forms.phone(phone);
        String validLicenseClass = Forms.required(licenseClass, 10, "License class");
        String validNote = status == StaffStatus.ACTIVE ? null : Forms.required(statusNote, 255, "Reason");

        StaffProfile s = id == null ? new StaffProfile() : drivers.findOne(id, StaffType.DRIVER)
                .orElseThrow(() -> new IllegalArgumentException("Driver not found."));
        String oldStatus = id == null || s.getStatus() == null ? null : s.getStatus().name();

        var hub = hubs.findById(hubId).orElseThrow(() -> new IllegalArgumentException("Choose a valid hub."));
        if (!hub.isActive() && (s.getHub() == null || !hub.getId().equals(s.getHub().getId()))) {
            throw new IllegalArgumentException("Choose an active hub.");
        }

        s.setHub(hub);
        s.setStaffType(StaffType.DRIVER);
        s.setEmployeeCode(code);
        s.setFullName(validName);
        s.setPhone(validPhone);
        s.setLicenseNo(license);
        s.setLicenseClass(validLicenseClass);
        s.setLicenseExpiry(licenseExpiry);
        s.setStatus(status);
        s.setStatusNote(validNote);
        StaffProfile saved = drivers.save(s);

        if (!status.name().equals(oldStatus)) {
            history.record("DRIVER", saved.getId(), code, saved.getFullName(),
                    oldStatus, status.name(), saved.getStatusNote());
        }
    }
}