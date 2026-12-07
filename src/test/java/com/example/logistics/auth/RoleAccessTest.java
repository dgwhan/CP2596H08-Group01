package com.example.logistics.auth;

import com.example.logistics.HomeController;
import com.example.logistics.tracking.controller.TrackingController;
import com.example.logistics.tracking.service.TrackingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = {HomeController.class, TrackingController.class})
@Import(SecurityConfig.class)
class RoleAccessTest {
    @Autowired MockMvc mvc;
    @MockitoBean TrackingService trackingService;

    @Test
    void anonymousCanTrackWithoutLogin() throws Exception {
        when(trackingService.find(any())).thenReturn(Optional.empty());
        mvc.perform(get("/tracking").param("code", "KG123"))
                .andExpect(status().isOk())
                .andExpect(view().name("tracking/result"));
    }

    @Test
    void anonymousIsSentToLoginForWorkPages() throws Exception {
        mvc.perform(get("/admin")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/home")).andExpect(redirectedUrl("/login"));
    }

    @Test
    @WithMockUser(roles = "SENDER")
    void senderCannotOpenAdminPages() throws Exception {
        mvc.perform(get("/admin")).andExpect(status().isForbidden());
        mvc.perform(get("/users")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "DRIVER")
    void driverCannotOpenFinance() throws Exception {
        mvc.perform(get("/finance")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "DELIVERYPERSON")
    void deliveryPersonPassesSecurityOnFieldPages() throws Exception {
        // qua được lớp bảo mật; 404 chỉ vì chưa có controller cho /my/trips
        mvc.perform(get("/my/trips")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminPassesSecurityOnAdminPages() throws Exception {
        mvc.perform(get("/admin")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "SENDER")
    void anyLoggedInUserCanOpenHome() throws Exception {
        mvc.perform(get("/home")).andExpect(status().isOk());
    }
}
