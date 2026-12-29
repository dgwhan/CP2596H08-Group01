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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverServiceTest {

    @Mock DriverRepository drivers;
    @Mock FleetHubRepository hubs;
    @Mock ResourceHistoryService history;

    DriverService service;
    Hub activeHub;

    @BeforeEach
    void setUp() {
        service = new DriverService(drivers, hubs, history);
        activeHub = new Hub();
        activeHub.setId(2L);
        activeHub.setName("Can Tho Hub");
        activeHub.setActive(true);
    }

    @Test
    void createDriverNormalizesFieldsAndRecordsHistory() {
        when(drivers.existsByEmployeeCode("DRV-010")).thenReturn(false);
        when(drivers.existsByLicenseNo("LIC-999")).thenReturn(false);
        when(hubs.findById(2L)).thenReturn(Optional.of(activeHub));
        when(drivers.save(any())).thenAnswer(inv -> {
            StaffProfile sp = inv.getArgument(0);
            sp.setId(101L);
            return sp;
        });

        LocalDate expiry = LocalDate.now().plusYears(1);
        service.save(null, 2L, " drv-010 ", "Nguyen Van A", "0901234567",
                " lic-999 ", "C", expiry, StaffStatus.ACTIVE, null);

        ArgumentCaptor<StaffProfile> captor = ArgumentCaptor.forClass(StaffProfile.class);
        verify(drivers).save(captor.capture());
        StaffProfile saved = captor.getValue();
        assertThat(saved.getEmployeeCode()).isEqualTo("DRV-010");
        assertThat(saved.getLicenseNo()).isEqualTo("LIC-999");
        assertThat(saved.getStaffType()).isEqualTo(StaffType.DRIVER);
        assertThat(saved.getStatus()).isEqualTo(StaffStatus.ACTIVE);
        assertThat(saved.getStatusNote()).isNull();

        verify(history).record("DRIVER", 101L, "DRV-010", "Nguyen Van A", null, "ACTIVE", null);
    }

    @Test
    void rejectDuplicateEmployeeCodeAndLicenseNo() {
        when(drivers.existsByEmployeeCode("DRV-001")).thenReturn(true);
        assertThatThrownBy(() -> service.save(null, 2L, "drv-001", "A", "0901234567",
                "LIC-1", "C", LocalDate.now().plusDays(60), StaffStatus.ACTIVE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("employee code");

        when(drivers.existsByEmployeeCode("DRV-002")).thenReturn(false);
        when(drivers.existsByLicenseNo("LIC-1")).thenReturn(true);
        assertThatThrownBy(() -> service.save(null, 2L, "drv-002", "A", "0901234567",
                "lic-1", "C", LocalDate.now().plusDays(60), StaffStatus.ACTIVE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("license number");
    }

    @Test
    void rejectInvalidInputsAndInactiveHub() {
        assertThatThrownBy(() -> service.save(null, null, "DRV-1", "A", "0901234567",
                "L1", "C", LocalDate.now().plusDays(10), StaffStatus.ACTIVE, null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> service.save(null, 2L, "DRV-1", "A", "0901234567",
                "L1", "C", null, StaffStatus.ACTIVE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("License expiry");

        Hub inactive = new Hub();
        inactive.setId(9L);
        inactive.setActive(false);
        when(drivers.existsByEmployeeCode("DRV-1")).thenReturn(false);
        when(drivers.existsByLicenseNo("L1")).thenReturn(false);
        when(hubs.findById(9L)).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> service.save(null, 9L, "DRV-1", "A", "0901234567",
                "L1", "C", LocalDate.now().plusDays(10), StaffStatus.ACTIVE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("active hub");
    }

    @Test
    void editStatusToInactiveRequiresReasonAndLogsHistory() {
        StaffProfile existing = new StaffProfile();
        existing.setId(50L);
        existing.setHub(activeHub);
        existing.setStaffType(StaffType.DRIVER);
        existing.setEmployeeCode("DRV-050");
        existing.setFullName("Tran B");
        existing.setStatus(StaffStatus.ACTIVE);

        when(drivers.existsByEmployeeCodeAndIdNot("DRV-050", 50L)).thenReturn(false);
        when(drivers.existsByLicenseNoAndIdNot("LIC-50", 50L)).thenReturn(false);
        when(drivers.findOne(50L, StaffType.DRIVER)).thenReturn(Optional.of(existing));
        when(hubs.findById(2L)).thenReturn(Optional.of(activeHub));

        assertThatThrownBy(() -> service.save(50L, 2L, "DRV-050", "Tran B", "0901234567",
                "LIC-50", "C", LocalDate.now().plusDays(10), StaffStatus.INACTIVE, "  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Reason");

        when(drivers.save(any())).thenAnswer(inv -> inv.getArgument(0));
        service.save(50L, 2L, "DRV-050", "Tran B", "0901234567",
                "LIC-50", "C", LocalDate.now().plusDays(10), StaffStatus.INACTIVE, "Resigned");

        verify(history).record("DRIVER", 50L, "DRV-050", "Tran B", "ACTIVE", "INACTIVE", "Resigned");
    }

    @Test
    void editWithoutStatusChangeDoesNotLogDuplicateHistory() {
        StaffProfile existing = new StaffProfile();
        existing.setId(50L);
        existing.setHub(activeHub);
        existing.setStaffType(StaffType.DRIVER);
        existing.setStatus(StaffStatus.ACTIVE);

        when(drivers.existsByEmployeeCodeAndIdNot("DRV-050", 50L)).thenReturn(false);
        when(drivers.existsByLicenseNoAndIdNot("LIC-50", 50L)).thenReturn(false);
        when(drivers.findOne(50L, StaffType.DRIVER)).thenReturn(Optional.of(existing));
        when(hubs.findById(2L)).thenReturn(Optional.of(activeHub));
        when(drivers.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.save(50L, 2L, "DRV-050", "Tran B", "0909998888",
                "LIC-50", "C", LocalDate.now().plusDays(10), StaffStatus.ACTIVE, null);

        verifyNoInteractions(history);
    }
}
