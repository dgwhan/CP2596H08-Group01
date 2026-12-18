package com.example.logistics.fleet.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.FleetHubRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ShipperService {
    private final DriverRepository staff;
    private final FleetHubRepository hubs;
    private final JdbcTemplate jdbc;
    private final ResourceHistoryService history;

    public List<Map<String, Object>> wardsOfHub(Long hubId) {
        return jdbc.queryForList("""
                SELECT id, name FROM ward_catalog
                WHERE is_active AND province_id = (SELECT province_id FROM hub WHERE id = ?)
                ORDER BY name""", hubId);
    }

    public List<Long> wardIdsOf(Long staffId) {
        return jdbc.queryForList("SELECT ward_id FROM staff_ward_assignment WHERE staff_id = ?", Long.class, staffId);
    }

    @Transactional
    public void save(Long id, Long hubId, String employeeCode, String fullName, String phone,
                     String vehicleType, int dailyCapacity, List<Long> wardIds,
                     StaffStatus status, String statusNote) {
        String code = Forms.required(employeeCode, 30, "Employee code").toUpperCase();
        if (id == null ? staff.existsByEmployeeCode(code) : staff.existsByEmployeeCodeAndIdNot(code, id))
            throw new IllegalArgumentException("This employee code already exists.");
        if (dailyCapacity < 1 || dailyCapacity > 500)
            throw new IllegalArgumentException("Daily capacity must be from 1 to 500.");
        if (wardIds == null || wardIds.isEmpty())
            throw new IllegalArgumentException("Choose at least one ward.");
        List<Long> allowed = wardsOfHub(hubId).stream()
                .map(w -> ((Number) w.get("id")).longValue()).toList();
        if (!allowed.containsAll(wardIds))
            throw new IllegalArgumentException("A ward is outside the hub's area.");

        StaffProfile s = id == null ? new StaffProfile() : staff.findOne(id, StaffType.DELIVERY)
                .orElseThrow(() -> new IllegalArgumentException("Shipper not found."));
        String oldStatus = s.getStatus() == null ? null : s.getStatus().name();

        s.setHub(hubs.findById(hubId).orElseThrow(() -> new IllegalArgumentException("Choose a valid hub.")));
        s.setStaffType(StaffType.DELIVERY);
        s.setEmployeeCode(code);
        s.setFullName(Forms.required(fullName, 150, "Full name"));
        s.setPhone(Forms.phone(phone));
        s.setVehicleType(Forms.required(vehicleType, 50, "Vehicle type"));
        s.setDailyCapacity((short) dailyCapacity);
        s.setStatus(status);
        s.setStatusNote(status == StaffStatus.ACTIVE ? null : Forms.required(statusNote, 255, "Reason"));
        staff.saveAndFlush(s);

        jdbc.update("DELETE FROM staff_ward_assignment WHERE staff_id = ?", s.getId());
        for (Long wardId : wardIds)
            jdbc.update("INSERT INTO staff_ward_assignment (staff_id, ward_id) VALUES (?, ?)", s.getId(), wardId);

        if (!status.name().equals(oldStatus)) {
            history.record("DELIVERY", s.getId(), code, s.getFullName(),
                    oldStatus, status.name(), s.getStatusNote());
        }
    }
}