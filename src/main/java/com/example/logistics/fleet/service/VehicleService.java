package com.example.logistics.fleet.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.Vehicle;
import com.example.logistics.entities.enums.VehicleStatus;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class VehicleService {
    private final VehicleRepository vehicles;
    private final FleetHubRepository hubs;

    /** id == null là thêm mới. Không có xóa: xe ngừng dùng thì chuyển sang RETIRED. */
    @Transactional
    public void save(Long id, Long hubId, String plateNo, String vehicleType, String licenseClass,
                     BigDecimal payloadKg, BigDecimal volumeM3, VehicleStatus status, String statusNote,
                     LocalDate inspectionExpiry, LocalDate insuranceExpiry) {
        String plate = Forms.required(plateNo, 15, "Plate number").toUpperCase();
        boolean taken = id == null ? vehicles.existsByPlateNo(plate) : vehicles.existsByPlateNoAndIdNot(plate, id);
        if (taken) throw new IllegalArgumentException("This plate number already exists.");
        if (payloadKg.signum() <= 0) throw new IllegalArgumentException("Payload must be greater than 0.");
        if (volumeM3.signum() <= 0) throw new IllegalArgumentException("Volume must be greater than 0.");

        Vehicle v = id == null ? new Vehicle() : vehicles.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found."));
        v.setHub(hubs.findById(hubId).orElseThrow(() -> new IllegalArgumentException("Choose a valid hub.")));
        v.setPlateNo(plate);
        v.setVehicleType(Forms.required(vehicleType, 50, "Vehicle type"));
        v.setRequiredLicenseClass(Forms.required(licenseClass, 10, "License class"));
        v.setPayloadKg(payloadKg);
        v.setVolumeM3(volumeM3);
        v.setStatus(status);
        boolean needsReason = status == VehicleStatus.MAINTENANCE || status == VehicleStatus.RETIRED;
        v.setStatusNote(needsReason ? Forms.required(statusNote, 255, "Reason") : null);
        v.setInspectionExpiry(inspectionExpiry);
        v.setInsuranceExpiry(insuranceExpiry);
        vehicles.save(v);
    }
}