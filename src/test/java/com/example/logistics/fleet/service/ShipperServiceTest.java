package com.example.logistics.fleet.service;

import com.example.logistics.entities.Hub;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.FleetHubRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShipperServiceTest {

    @Mock DriverRepository staff;
    @Mock FleetHubRepository hubs;
    @Mock JdbcTemplate jdbc;
    @Mock ResourceHistoryService history;

    ShipperService service;
    Hub activeHub;

    @BeforeEach
    void setUp() {
        service = new ShipperService(staff, hubs, jdbc, history);
        activeHub = new Hub();
        activeHub.setId(1L);
        activeHub.setName("Ninh Kieu Hub");
        activeHub.setActive(true);
    }

    @Test
    void createCourierDeduplicatesWardsAndRecordsHistory() {
        when(staff.existsByEmployeeCode("DLV-010")).thenReturn(false);
        when(hubs.findById(1L)).thenReturn(Optional.of(activeHub));
        when(jdbc.queryForList(contains("FROM ward_catalog"), eq(1L)))
                .thenReturn(List.of(Map.of("id", 10L, "name", "Ward A"), Map.of("id", 20L, "name", "Ward B")));
        when(staff.saveAndFlush(any())).thenAnswer(inv -> {
            StaffProfile s = inv.getArgument(0);
            s.setId(201L);
            return s;
        });

        service.save(null, 1L, "dlv-010", "Le Van C", "0901234567",
                "Motorbike", 40, List.of(10L, 10L, 20L), StaffStatus.ACTIVE, null);

        verify(jdbc).update("DELETE FROM staff_ward_assignment WHERE staff_id = ?", 201L);
        verify(jdbc, times(1)).update("INSERT INTO staff_ward_assignment (staff_id, ward_id) VALUES (?, ?)", 201L, 10L);
        verify(jdbc, times(1)).update("INSERT INTO staff_ward_assignment (staff_id, ward_id) VALUES (?, ?)", 201L, 20L);
        verify(history).record("DELIVERY", 201L, "DLV-010", "Le Van C", null, "ACTIVE", null);
    }

    @Test
    void rejectInvalidCapacityEmptyWardsAndOutOfAreaWards() {
        when(staff.existsByEmployeeCode("DLV-010")).thenReturn(false);

        assertThatThrownBy(() -> service.save(null, 1L, "DLV-010", "C", "0901234567",
                "Motorbike", 0, List.of(10L), StaffStatus.ACTIVE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1 to 500");

        assertThatThrownBy(() -> service.save(null, 1L, "DLV-010", "C", "0901234567",
                "Motorbike", 501, List.of(10L), StaffStatus.ACTIVE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1 to 500");

        assertThatThrownBy(() -> service.save(null, 1L, "DLV-010", "C", "0901234567",
                "Motorbike", 30, List.of(), StaffStatus.ACTIVE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least one ward");

        when(hubs.findById(1L)).thenReturn(Optional.of(activeHub));
        when(jdbc.queryForList(contains("FROM ward_catalog"), eq(1L)))
                .thenReturn(List.of(Map.of("id", 10L, "name", "Ward A")));

        assertThatThrownBy(() -> service.save(null, 1L, "DLV-010", "C", "0901234567",
                "Motorbike", 30, List.of(999L), StaffStatus.ACTIVE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("outside the hub's area");
    }

    @Test
    void editStatusLogsDeliveryTypeInHistory() {
        StaffProfile existing = new StaffProfile();
        existing.setId(30L);
        existing.setHub(activeHub);
        existing.setStaffType(StaffType.DELIVERY);
        existing.setStatus(StaffStatus.ACTIVE);

        when(staff.existsByEmployeeCodeAndIdNot("DLV-030", 30L)).thenReturn(false);
        when(staff.findOne(30L, StaffType.DELIVERY)).thenReturn(Optional.of(existing));
        when(hubs.findById(1L)).thenReturn(Optional.of(activeHub));
        when(jdbc.queryForList(contains("FROM ward_catalog"), eq(1L)))
                .thenReturn(List.of(Map.of("id", 10L, "name", "Ward A")));
        when(staff.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        service.save(30L, 1L, "DLV-030", "Courier", "0901234567",
                "Motorbike", 25, List.of(10L), StaffStatus.ON_LEAVE, "Annual leave");

        verify(history).record("DELIVERY", 30L, "DLV-030", "Courier", "ACTIVE", "ON_LEAVE", "Annual leave");
    }
}
