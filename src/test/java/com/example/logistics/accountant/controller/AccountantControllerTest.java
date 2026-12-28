package com.example.logistics.accountant.controller;

import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.order.service.PriceTableAlert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AccountantController.class)
@Import(SecurityConfig.class)
class AccountantControllerTest {

    @MockitoBean PriceTableAlert priceAlerts;
    @Autowired
    private MockMvc mvc;

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void accountantCanOpenAllFinanceLayoutPages() throws Exception {
        mvc.perform(get("/finance")).andExpect(status().isOk()).andExpect(view().name("accountant/pages/overview"));
        mvc.perform(get("/cod")).andExpect(status().isOk()).andExpect(view().name("accountant/pages/module-placeholder"));
        mvc.perform(get("/receivables")).andExpect(status().isOk()).andExpect(view().name("accountant/pages/module-placeholder"));
        mvc.perform(get("/payroll")).andExpect(status().isOk()).andExpect(view().name("accountant/pages/module-placeholder"));
    }

    @Test
    @WithMockUser(roles = "SENDER")
    void nonAccountantCannotOpenFinancePages() throws Exception {
        mvc.perform(get("/finance")).andExpect(status().isForbidden());
        mvc.perform(get("/cod")).andExpect(status().isForbidden());
        mvc.perform(get("/receivables")).andExpect(status().isForbidden());
        mvc.perform(get("/payroll")).andExpect(status().isForbidden());
        mvc.perform(get("/bank-verifications")).andExpect(status().isForbidden());
    }

    @Test
    void anonymousIsRedirectedToLogin() throws Exception {
        mvc.perform(get("/finance")).andExpect(redirectedUrl("/login"));
    }
}
