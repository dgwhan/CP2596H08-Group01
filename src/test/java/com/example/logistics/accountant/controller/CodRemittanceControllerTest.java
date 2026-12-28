package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.CodStaffDetailPage;
import com.example.logistics.accountant.repository.CodRemittanceRepository;
import com.example.logistics.accountant.repository.CodCollectionRepository;
import com.example.logistics.accountant.service.CodRemittanceService;
import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.CodRemittance;
import com.example.logistics.entities.CodCollection;
import com.example.logistics.entities.ShipmentOrder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CodRemittanceController.class)
@Import(SecurityConfig.class)
class CodRemittanceControllerTest {
    @MockitoBean CodRemittanceService service;
    @MockitoBean CodRemittanceRepository remittances;
    @MockitoBean CodCollectionRepository codCollections;
    @Autowired MockMvc mvc;

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void remittanceFormRendersConfirmationAmountsWithoutTemplateParseFailure() throws Exception {
        StaffProfile staff = new StaffProfile();
        staff.setId(12L);
        staff.setEmployeeCode("NV-012");
        staff.setFullName("Staff name");
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        var page = PageRequest.of(0, 20);
        when(service.findPending(12L, "", today, page))
                .thenReturn(new CodStaffDetailPage(staff, new PageImpl<>(List.of(), page, 1), 1));
        when(service.sumPending(12L, today)).thenReturn(new BigDecimal("8500000"));

        mvc.perform(get("/accountant/cod/staff/12/remittance").param("businessDate", today.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-staff-code=\"NV-012\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-expected=\"8.500.000 đ\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"8.500.000\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Confirm remittance")));
    }

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void remittanceDetailLoadsStaffForTemplateRendering() throws Exception {
        StaffProfile staff = new StaffProfile();
        staff.setId(2L);
        staff.setEmployeeCode("NV-0012");
        staff.setFullName("Staff name");
        CodRemittance remittance = new CodRemittance();
        remittance.setId(33L);
        remittance.setStaff(staff);
        remittance.setRemittanceNo("COD-20261228-33");
        remittance.setBusinessDate(LocalDate.now());
        remittance.setReceivedAt(Instant.now());
        remittance.setExpectedTotal(new BigDecimal("1000"));
        remittance.setReceivedTotal(new BigDecimal("900"));
        remittance.setDiffAmount(new BigDecimal("100"));
        when(remittances.findDetailsById(33L)).thenReturn(java.util.Optional.of(remittance));
        var page = PageRequest.of(0, 20);
        ShipmentOrder order = new ShipmentOrder();
        order.setWaybillNo("KG-000123");
        CodCollection collection = new CodCollection();
        collection.setOrder(order);
        collection.setCollectedAt(Instant.now());
        collection.setCollectedAmount(new BigDecimal("900"));
        when(codCollections.findByRemittanceId(33L, page)).thenReturn(new PageImpl<>(List.of(collection), page, 1));

        mvc.perform(get("/accountant/cod/remittances/33"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("NV-0012 · Staff name")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("COD-20261228-33")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("KG-000123")));
    }
}
