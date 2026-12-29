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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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

    public Map<Long, String> wardNamesByStaff() {
        Map<Long, String> result = new LinkedHashMap<>();
        jdbc.query("""
                SELECT swa.staff_id, string_agg(w.name, ', ' ORDER BY w.name) AS ward_names
                FROM staff_ward_assignment swa
                JOIN ward_catalog w ON w.id = swa.ward_id
                GROUP BY swa.staff_id""",
                rs -> {
                    result.put(rs.getLong("staff_id"), rs.getString("ward_names"));
                });
        return result;
    }

    @Transactional
    public void save(Long id, Long hubId, String employeeCode, String fullName, String phone,
                     String vehicleType, Integer dailyCapacity, List<Long> wardIds,
                     StaffStatus status, String statusNote) {
        if (hubId == null) throw new IllegalArgumentException("Choose a valid hub.");
        if (status == null) throw new IllegalArgumentException("Status is required.");
        String code = Forms.required(employeeCode, 30, "Employee code").toUpperCase();
        if (id == null ? staff.existsByEmployeeCode(code) : staff.existsByEmployeeCodeAndIdNot(code, id))
            throw new IllegalArgumentException("This employee code already exists.");
        if (dailyCapacity == null || dailyCapacity < 1 || dailyCapacity > 500)
            throw new IllegalArgumentException("Daily capacity must be from 1 to 500.");
        List<Long> uniqueWards = wardIds == null ? List.of()
                : wardIds.stream().filter(Objects::nonNull).distinct().toList();
        if (uniqueWards.isEmpty())
            throw new IllegalArgumentException("Choose at least one ward.");

        String validName = Forms.required(fullName, 150, "Full name");
        String validPhone = Forms.phone(phone);
        String validVehicleType = Forms.required(vehicleType, 50, "Vehicle type");
        String validNote = status == StaffStatus.ACTIVE ? null : Forms.required(statusNote, 255, "Reason");

        StaffProfile s = id == null ? new StaffProfile() : staff.findOne(id, StaffType.DELIVERY)
                .orElseThrow(() -> new IllegalArgumentException("Shipper not found."));
        var hub = hubs.findById(hubId).orElseThrow(() -> new IllegalArgumentException("Choose a valid hub."));
        if (!hub.isActive() && (s.getHub() == null || !hub.getId().equals(s.getHub().getId()))) {
            throw new IllegalArgumentException("Choose an active hub.");
        }

        List<Long> allowed = wardsOfHub(hubId).stream()
                .map(w -> ((Number) w.get("id")).longValue()).toList();
        if (!allowed.containsAll(uniqueWards))
            throw new IllegalArgumentException("A ward is outside the hub's area.");

        String oldStatus = id == null || s.getStatus() == null ? null : s.getStatus().name();

        s.setHub(hub);
        s.setStaffType(StaffType.DELIVERY);
        s.setEmployeeCode(code);
        s.setFullName(validName);
        s.setPhone(validPhone);
        s.setVehicleType(validVehicleType);
        s.setDailyCapacity(dailyCapacity.shortValue());
        s.setStatus(status);
        s.setStatusNote(validNote);
        staff.saveAndFlush(s);

        jdbc.update("DELETE FROM staff_ward_assignment WHERE staff_id = ?", s.getId());
        for (Long wardId : uniqueWards)
            jdbc.update("INSERT INTO staff_ward_assignment (staff_id, ward_id) VALUES (?, ?)", s.getId(), wardId);

        if (!status.name().equals(oldStatus)) {
            history.record("DELIVERY", s.getId(), code, s.getFullName(),
                    oldStatus, status.name(), s.getStatusNote());
        }
    }
}