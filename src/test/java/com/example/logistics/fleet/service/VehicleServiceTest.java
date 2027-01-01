package com.example.logistics.fleet.service;

import com.example.logistics.entities.Hub;
import com.example.logistics.entities.Vehicle;
import com.example.logistics.entities.enums.VehicleStatus;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {

    @Mock VehicleRepository vehicles;
    @Mock FleetHubRepository hubs;
    @Mock JdbcTemplate jdbc;
    @Mock ResourceHistoryService history;

    VehicleService service;
    Hub activeHub;

    @BeforeEach
    void setUp() {
        service = new VehicleService(vehicles, hubs, jdbc, history);
        activeHub = new Hub();
        activeHub.setId(2L);
        activeHub.setName("Can Tho Hub");
        activeHub.setActive(true);
    }

    @Test
    void createVehicleValidatesPlateAndRecordsHistory() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("65C-12345"), isNull(), isNull())).thenReturn(0);
        when(hubs.findById(2L)).thenReturn(Optional.of(activeHub));
        when(vehicles.save(any())).thenAnswer(inv -> {
            Vehicle v = inv.getArgument(0);
            v.setId(301L);
            return v;
        });

        LocalDate ins = LocalDate.now().plusMonths(6);
        LocalDate insur = LocalDate.now().plusMonths(12);
        service.save(null, 2L, "65c-12345", "Truck 2.5T", "C",
                new BigDecimal("2500.00"), new BigDecimal("12.50"),
                VehicleStatus.AVAILABLE, null, ins, insur);

        verify(history).record("VEHICLE", 301L, "65C-12345", "Truck 2.5T", null, "AVAILABLE", null);
    }

    @Test
    void rejectInvalidPlateDuplicatePlateAndInvalidNumbers() {
        assertThatThrownBy(() -> service.save(null, 2L, "ABC-123", "Van", "B",
                new BigDecimal("1000"), new BigDecimal("5"),
                VehicleStatus.AVAILABLE, null, LocalDate.now().plusDays(10), LocalDate.now().plusDays(10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Plate number is invalid");

        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("65C12345"), isNull(), isNull())).thenReturn(1);
        assertThatThrownBy(() -> service.save(null, 2L, "65C12345", "Van", "B",
                new BigDecimal("1000"), new BigDecimal("5"),
                VehicleStatus.AVAILABLE, null, LocalDate.now().plusDays(10), LocalDate.now().plusDays(10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");

        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("65C-99999"), isNull(), isNull())).thenReturn(0);
        assertThatThrownBy(() -> service.save(null, 2L, "65C-99999", "Van", "B",
                BigDecimal.ZERO, new BigDecimal("5"),
                VehicleStatus.AVAILABLE, null, LocalDate.now().plusDays(10), LocalDate.now().plusDays(10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Payload");

        assertThatThrownBy(() -> service.save(null, 2L, "65C-99999", "Van", "B",
                new BigDecimal("1000"), null,
                VehicleStatus.AVAILABLE, null, LocalDate.now().plusDays(10), LocalDate.now().plusDays(10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Volume");
    }

    @Test
    void rejectManualInUseAndMissingMaintenanceReason() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("65C-99999"), isNull(), isNull())).thenReturn(0);

        assertThatThrownBy(() -> service.save(null, 2L, "65C-99999", "Van", "B",
                new BigDecimal("1000"), new BigDecimal("5"),
                VehicleStatus.IN_USE, null, LocalDate.now().plusDays(10), LocalDate.now().plusDays(10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("On a trip");

        assertThatThrownBy(() -> service.save(null, 2L, "65C-99999", "Van", "B",
                new BigDecimal("1000"), new BigDecimal("5"),
                VehicleStatus.RETIRED, "", LocalDate.now().plusDays(10), LocalDate.now().plusDays(10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Reason");
    }

    @Test
    void retireVehicleLogsHistoryWithReason() {
        Vehicle existing = new Vehicle();
        existing.setId(44L);
        existing.setHub(activeHub);
        existing.setStatus(VehicleStatus.AVAILABLE);

        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("65C-44444"), eq(44L), eq(44L))).thenReturn(0);
        when(vehicles.findById(44L)).thenReturn(Optional.of(existing));
        when(hubs.findById(2L)).thenReturn(Optional.of(activeHub));
        when(vehicles.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.save(44L, 2L, "65C-44444", "Truck", "C",
                new BigDecimal("2000"), new BigDecimal("10"),
                VehicleStatus.RETIRED, "End of lease",
                LocalDate.now().plusDays(10), LocalDate.now().plusDays(10));

        verify(history).record("VEHICLE", 44L, "65C-44444", "Truck", "AVAILABLE", "RETIRED", "End of lease");
    }
}
