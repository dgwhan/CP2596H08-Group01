package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.CodStaffDetailPage;
import com.example.logistics.accountant.service.CodRemittanceService;
import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.entities.StaffProfile;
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
import java.time.Instant;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(CodStaffController.class)
@Import(SecurityConfig.class)
class CodStaffControllerTest {
    @MockitoBean CodRemittanceService remittances;
    @Autowired MockMvc mvc;

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void staffListUsesTodayForOverdueFilterAndTwentyRows() throws Exception {
        var page = PageRequest.of(2, 20);
        Instant todayStart = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                .atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
        when(remittances.findStaffHoldingCod("NV-012", todayStart, "oldest", page))
                .thenReturn(new PageImpl<>(List.of(), page, 0));

        mvc.perform(get("/accountant/cod/staff")
                        .param("keyword", "NV-012")
                        .param("beforeDate", LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString())
                        .param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(view().name("accountant/pages/cod-staff-list"))
                .andExpect(model().attribute("keyword", "NV-012"))
                .andExpect(model().attribute("beforeDate", LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))));

        verify(remittances).findStaffHoldingCod("NV-012", todayStart, "oldest", page);
    }

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void staffDetailKeepsFullTotalsSeparateFromFilteredPage() throws Exception {
        StaffProfile staff = new StaffProfile();
        staff.setId(12L);
        staff.setEmployeeCode("NV-012");
        staff.setFullName("Nguyễn Văn A");
        var page = PageRequest.of(1, 20);
        var detail = new CodStaffDetailPage(staff, new PageImpl<>(List.of(), page, 21), 45);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        when(remittances.findPending(12L, "KG-001", today, page)).thenReturn(detail);
        when(remittances.sumPending(12L, today)).thenReturn(new BigDecimal("8500000"));

        mvc.perform(get("/accountant/cod/staff/12").param("waybill", "KG-001")
                        .param("throughDate", today.toString()).param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("accountant/pages/cod-staff-detail"))
                .andExpect(model().attribute("pendingCount", 45L))
                .andExpect(model().attribute("pendingTotal", new BigDecimal("8500000")))
                .andExpect(model().attribute("throughDate", today));

        verify(remittances).findPending(12L, "KG-001", today, page);
        verify(remittances).sumPending(12L, today);
    }

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void staffDetailRejectsFutureRemittanceDate() throws Exception {
        LocalDate future = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1);

        mvc.perform(get("/accountant/cod/staff/12").param("throughDate", future.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "SENDER")
    void nonAccountantCannotOpenCodStaffPages() throws Exception {
        mvc.perform(get("/accountant/cod/staff")).andExpect(status().isForbidden());
    }
}
