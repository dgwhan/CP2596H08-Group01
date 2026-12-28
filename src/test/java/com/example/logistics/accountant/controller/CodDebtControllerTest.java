package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.service.CodDebtService;
import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.entities.StaffCodDebt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(CodDebtController.class)
@Import(SecurityConfig.class)
class CodDebtControllerTest {
    @MockitoBean CodDebtService service;
    @Autowired MockMvc mvc;

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void debtListTemplateIsAvailable() throws Exception {
        var page = PageRequest.of(0, 20);
        when(service.search("", "", page)).thenReturn(new PageImpl<StaffCodDebt>(List.of(), page, 0));
        mvc.perform(get("/accountant/cod/debts"))
                .andExpect(status().isOk())
                .andExpect(view().name("accountant/pages/cod-debt-list"));
    }
}
