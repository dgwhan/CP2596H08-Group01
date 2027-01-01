package com.example.logistics.fleet.controller;

import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.entities.Hub;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.Vehicle;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.entities.enums.VehicleStatus;
import com.example.logistics.fleet.job.DocumentExpiryJob;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.fleet.repository.VehicleRepository;
import com.example.logistics.fleet.service.AccountRequestService;
import com.example.logistics.fleet.service.DriverService;
import com.example.logistics.fleet.service.ResourceHistoryService;
import com.example.logistics.fleet.service.ShipperService;
import com.example.logistics.fleet.service.VehicleService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.repository.TripRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        DispatchController.class,
        DriverController.class,
        ShipperController.class,
        VehicleController.class,
        FleetHistoryController.class,
        AccountRequestController.class
})
@Import(SecurityConfig.class)
class FleetControllerWebMvcTest {

    @Autowired MockMvc mvc;

    @MockitoBean DispatcherStaffRepository dispatcherRepo;
    @MockitoBean DocumentExpiryJob expiryJob;
    @MockitoBean DriverService driverService;
    @MockitoBean DriverRepository driverRepo;
    @MockitoBean FleetHubRepository hubRepo;
    @MockitoBean AccountRequestService accountRequestService;
    @MockitoBean ShipperService shipperService;
    @MockitoBean VehicleService vehicleService;
    @MockitoBean VehicleRepository vehicleRepo;
    @MockitoBean ResourceHistoryService historyService;
    @MockitoBean ShipmentOrderRepository orderRepo;
    @MockitoBean TripRepository tripRepo;

    Hub hub;

    @BeforeEach
    void setUp() {
        hub = new Hub();
        hub.setId(2L);
        hub.setCode("HUB-CT-02");
        hub.setName("Can Tho Hub");
        hub.setActive(true);
    }

    @Test
    void anonymousIsRedirectedToLoginOnDsp1Urls() throws Exception {
        mvc.perform(get("/dispatch")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/staff")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/staff/shippers")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/vehicles")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/dispatch/history")).andExpect(redirectedUrl("/login"));
    }

    @Test
    @WithMockUser(roles = "SENDER")
    void nonDispatcherGetsForbiddenOnDsp1Urls() throws Exception {
        mvc.perform(get("/dispatch")).andExpect(status().isForbidden());
        mvc.perform(get("/staff")).andExpect(status().isForbidden());
        mvc.perform(get("/staff/shippers")).andExpect(status().isForbidden());
        mvc.perform(get("/vehicles")).andExpect(status().isForbidden());
        mvc.perform(get("/dispatch/history")).andExpect(status().isForbidden());
        mvc.perform(post("/staff/request-account").with(csrf()).param("id", "1")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "dispatcher@kargo.vn", roles = "DISPATCHER")
    void dispatcherCanRenderAllDsp1PagesSafelyWithSeedLikeNulls() throws Exception {
        StaffProfile dispatcher = new StaffProfile();
        dispatcher.setId(1L);
        dispatcher.setHub(hub);
        when(dispatcherRepo.findByLoginEmail("dispatcher@kargo.vn")).thenReturn(Optional.of(dispatcher));
        when(expiryJob.alertsForHub(2L)).thenReturn(List.of(Map.of(
                "message", "Vehicle 65C-12345: inspection expires on 2026-12-30",
                "expired", false)));
        when(expiryJob.tripReassignmentWarningsForHub(2L)).thenReturn(List.of(Map.of(
                "trip_code", "TRP-001",
                "trip_date", "2026-12-25",
                "trip_status", "ASSIGNED",
                "resource_code", "DRV-002")));
        when(expiryJob.warningDays()).thenReturn(30);

        mvc.perform(get("/dispatch"))
                .andExpect(status().isOk())
                .andExpect(view().name("fleet/overview"))
                .andExpect(content().string(containsString("65C-12345")))
                .andExpect(content().string(containsString("TRP-001")));

        StaffProfile seededDriver = new StaffProfile();
        seededDriver.setId(2L);
        seededDriver.setHub(hub);
        seededDriver.setEmployeeCode("DRV-001");
        seededDriver.setFullName("Tran Van Tai");
        seededDriver.setPhone("0901000003");
        seededDriver.setStaffType(StaffType.DRIVER);
        seededDriver.setStatus(StaffStatus.ACTIVE);

        when(driverRepo.search(StaffType.DRIVER, "")).thenReturn(List.of(seededDriver));
        when(hubRepo.findByIsActiveTrueOrderByName()).thenReturn(List.of(hub));
        when(accountRequestService.requestedStaffIds()).thenReturn(Set.of());

        mvc.perform(get("/staff"))
                .andExpect(status().isOk())
                .andExpect(view().name("fleet/drivers"))
                .andExpect(content().string(containsString("DRV-001")))
                .andExpect(content().string(containsString("Missing")));

        StaffProfile seededCourier = new StaffProfile();
        seededCourier.setId(3L);
        seededCourier.setHub(hub);
        seededCourier.setEmployeeCode("DLV-001");
        seededCourier.setFullName("Le Hoang Giao");
        seededCourier.setPhone("0901000004");
        seededCourier.setStaffType(StaffType.DELIVERY);
        seededCourier.setStatus(StaffStatus.ACTIVE);

        when(driverRepo.search(StaffType.DELIVERY, "")).thenReturn(List.of(seededCourier));
        when(shipperService.wardsOfHub(2L)).thenReturn(List.of(Map.of("id", 31135L, "name", "Ninh Kieu")));
        when(shipperService.wardNamesByStaff()).thenReturn(Map.of(3L, "Ninh Kieu"));

        mvc.perform(get("/staff/shippers"))
                .andExpect(status().isOk())
                .andExpect(view().name("fleet/shippers"))
                .andExpect(content().string(containsString("DLV-001")))
                .andExpect(content().string(containsString("Ninh Kieu")));

        Vehicle vehicle = new Vehicle();
        vehicle.setId(10L);
        vehicle.setHub(hub);
        vehicle.setPlateNo("65C-12345");
        vehicle.setVehicleType("Truck 2.5T");
        vehicle.setRequiredLicenseClass("C");
        vehicle.setPayloadKg(new BigDecimal("2500.00"));
        vehicle.setVolumeM3(new BigDecimal("12.00"));
        vehicle.setStatus(VehicleStatus.AVAILABLE);
        vehicle.setInspectionExpiry(LocalDate.now().plusDays(10));
        vehicle.setInsuranceExpiry(LocalDate.now().plusDays(90));

        when(vehicleRepo.findByPlateNoContainingIgnoreCaseOrderByPlateNo("")).thenReturn(List.of(vehicle));

        mvc.perform(get("/vehicles"))
                .andExpect(status().isOk())
                .andExpect(view().name("fleet/vehicles"))
                .andExpect(content().string(containsString("65C-12345")))
                .andExpect(content().string(containsString("Expiring soon")));

        when(historyService.findHistory("DELIVERY")).thenReturn(List.of());
        when(historyService.statusSummary()).thenReturn(Map.of(
                "active_drivers", 1,
                "active_shippers", 1,
                "available_vehicles", 1,
                "in_use_vehicles", 0,
                "unavailable_drivers", 0,
                "unavailable_shippers", 0,
                "unavailable_vehicles", 0));
        when(historyService.staffUtilization()).thenReturn(List.of());
        when(historyService.vehicleUtilization()).thenReturn(List.of());

        mvc.perform(get("/dispatch/history").param("type", "SHIPPER"))
                .andExpect(status().isOk())
                .andExpect(view().name("fleet/history"))
                .andExpect(model().attribute("type", "DELIVERY"));
    }

    @Test
    @WithMockUser(roles = "DISPATCHER")
    void postDriverAndVehicleHandleValidationAndSuccessFlash() throws Exception {
        doThrow(new IllegalArgumentException("This license number already exists."))
                .when(driverService).save(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());

        mvc.perform(post("/staff").with(csrf())
                        .param("hubId", "2")
                        .param("employeeCode", "DRV-010")
                        .param("fullName", "Nguyen Van A")
                        .param("phone", "0901234567")
                        .param("licenseNo", "LIC-1")
                        .param("licenseClass", "C")
                        .param("licenseExpiry", "2027-01-01")
                        .param("status", "ACTIVE"))
                .andExpect(redirectedUrl("/staff"))
                .andExpect(flash().attribute("error", "This license number already exists."));

        mvc.perform(post("/vehicles").with(csrf())
                        .param("hubId", "2")
                        .param("plateNo", "65C-12345")
                        .param("vehicleType", "Truck")
                        .param("requiredLicenseClass", "C")
                        .param("payloadKg", "2000")
                        .param("volumeM3", "10")
                        .param("status", "AVAILABLE")
                        .param("inspectionExpiry", "2027-01-01")
                        .param("insuranceExpiry", "2027-01-01"))
                .andExpect(redirectedUrl("/vehicles"))
                .andExpect(flash().attribute("ok", "Saved."));

        verify(vehicleService).save(eq(null), eq(2L), eq("65C-12345"), eq("Truck"), eq("C"),
                eq(new BigDecimal("2000")), eq(new BigDecimal("10")),
                eq(VehicleStatus.AVAILABLE), eq(null),
                eq(LocalDate.of(2027, 1, 1)), eq(LocalDate.of(2027, 1, 1)));
    }
}
