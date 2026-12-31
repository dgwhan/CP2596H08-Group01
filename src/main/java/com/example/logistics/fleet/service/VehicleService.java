package com.example.logistics.fleet.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.Vehicle;
import com.example.logistics.entities.enums.VehicleStatus;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class VehicleService {
    private final VehicleRepository vehicles;
    private final FleetHubRepository hubs;
    private final JdbcTemplate jdbc;
    private final ResourceHistoryService history;

    private static final BigDecimal MAX_PAYLOAD = new BigDecimal("99999999.99");
    private static final BigDecimal MAX_VOLUME = new BigDecimal("999999.99");

    /** id == null là thêm mới. Không có xóa: xe ngừng dùng thì chuyển sang RETIRED. */
    @Transactional
    public void save(Long id, Long hubId, String plateNo, String vehicleType, String licenseClass,
                     BigDecimal payloadKg, BigDecimal volumeM3, VehicleStatus status, String statusNote,
                     LocalDate inspectionExpiry, LocalDate insuranceExpiry) {
        if (hubId == null) throw new IllegalArgumentException("Choose a valid hub.");
        if (status == null) throw new IllegalArgumentException("Status is required.");
        String plate = Forms.required(plateNo, 15, "Plate number").toUpperCase();
        String compact = plate.replaceAll("[^A-Z0-9]", "");
        if (!compact.matches("\\d{2}[A-Z][A-Z0-9]?\\d{4,5}"))
            throw new IllegalArgumentException("Plate number is invalid. Example: 65C-12345 or 65A-123.45");
        if (isPlateTaken(plate, id)) throw new IllegalArgumentException("This plate number already exists.");

        if (payloadKg == null || payloadKg.signum() <= 0 || payloadKg.compareTo(MAX_PAYLOAD) > 0)
            throw new IllegalArgumentException("Payload must be greater than 0 and within valid range.");
        if (volumeM3 == null || volumeM3.signum() <= 0 || volumeM3.compareTo(MAX_VOLUME) > 0)
            throw new IllegalArgumentException("Volume must be greater than 0 and within valid range.");

        Forms.number(payloadKg, 8, 2, "Payload");
        Forms.number(volumeM3, 6, 2, "Volume");

        if (inspectionExpiry == null) throw new IllegalArgumentException("Inspection expiry is required.");
        if (insuranceExpiry == null) throw new IllegalArgumentException("Insurance expiry is required.");

        String validVehicleType = Forms.required(vehicleType, 50, "Vehicle type");
        String validLicenseClass = Forms.required(licenseClass, 10, "License class");
        boolean needsReason = status == VehicleStatus.MAINTENANCE || status == VehicleStatus.RETIRED;
        String validNote = needsReason ? Forms.required(statusNote, 255, "Reason") : null;

        Vehicle v = id == null ? new Vehicle() : vehicles.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found."));
        String oldStatus = id == null || v.getStatus() == null ? null : v.getStatus().name();
        boolean wasInUse = id != null && v.getStatus() == VehicleStatus.IN_USE;
        if (status == VehicleStatus.IN_USE && !wasInUse)
            throw new IllegalArgumentException("'On a trip' is set automatically when a trip starts.");

        var hub = hubs.findById(hubId).orElseThrow(() -> new IllegalArgumentException("Choose a valid hub."));
        if (!hub.isActive() && (v.getHub() == null || !hub.getId().equals(v.getHub().getId()))) {
            throw new IllegalArgumentException("Choose an active hub.");
        }

        v.setHub(hub);
        v.setPlateNo(plate);
        v.setVehicleType(validVehicleType);
        v.setRequiredLicenseClass(validLicenseClass);
        v.setPayloadKg(payloadKg);
        v.setVolumeM3(volumeM3);
        v.setStatus(status);
        v.setStatusNote(validNote);
        v.setInspectionExpiry(inspectionExpiry);
        v.setInsuranceExpiry(insuranceExpiry);
        Vehicle saved = vehicles.save(v);

        if (!status.name().equals(oldStatus)) {
            history.record("VEHICLE", saved.getId(), saved.getPlateNo(), saved.getVehicleType(),
                    oldStatus, status.name(), saved.getStatusNote());
        }
    }

    /** So sánh bỏ dấu gạch, dấu chấm, khoảng trắng: 65C-12345 và 65C12345 là một xe. */
    private boolean isPlateTaken(String plate, Long id) {
        Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM vehicle
                WHERE regexp_replace(upper(plate_no), '[^A-Z0-9]', '', 'g') = regexp_replace(?, '[^A-Z0-9]', '', 'g')
                  AND (?::bigint IS NULL OR id <> ?::bigint)""", Integer.class, plate, id, id);
        return count != null && count > 0;
    }
}
