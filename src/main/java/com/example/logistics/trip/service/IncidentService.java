package com.example.logistics.trip.service;

import com.example.logistics.entities.Incident;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.Trip;
import com.example.logistics.entities.enums.IncidentSeverity;
import com.example.logistics.entities.enums.IncidentStatus;
import com.example.logistics.trip.repository.IncidentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Sự cố hiện trường tự tạo cho DSP-4. Gọi trong transaction của nghiệp vụ phát sinh. */
@Service
@RequiredArgsConstructor
public class IncidentService {
    private final IncidentRepository incidents;

    /** Sự cố trên chuyến: bưu cục phụ trách là bưu cục của chuyến. */
    public void onTrip(String type, IncidentSeverity severity, ShipmentOrder order, Trip trip, String description) {
        open(type, severity, order, trip, null, description);
    }

    /** Quét sai: giao cho chính nhân viên quét, vì mã lạ không gắn được với đơn hay chuyến nào. */
    public void wrongScan(ShipmentOrder order, StaffProfile scannedBy, String description) {
        open("WRONG_SCAN", IncidentSeverity.LOW, order, null, scannedBy, description);
    }

    private void open(String type, IncidentSeverity severity, ShipmentOrder order, Trip trip, StaffProfile assignee,
                      String description) {
        Incident i = new Incident();
        i.setId(incidents.nextId());
        i.setIncidentNo("INC-" + i.getId());
        i.setIncidentType(type);
        i.setSeverity(severity);
        i.setStatus(IncidentStatus.OPEN);
        i.setOrder(order);
        i.setTrip(trip);
        i.setAssignee(assignee);
        i.setDescription(description);
        incidents.save(i);
    }
}
