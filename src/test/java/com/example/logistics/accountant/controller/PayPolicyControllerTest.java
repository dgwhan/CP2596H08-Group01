package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.PayPolicyAdjustmentRow;
import com.example.logistics.accountant.dto.PayPolicyForm;
import com.example.logistics.accountant.dto.PayPolicyListItem;
import com.example.logistics.accountant.dto.PolicyEffectivity;
import com.example.logistics.accountant.service.PayPolicyFormService;
import com.example.logistics.accountant.service.PayPolicyService;
import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.entities.PayPolicy;
import com.example.logistics.entities.enums.StaffType;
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

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(PayPolicyController.class)
@Import(SecurityConfig.class)
class PayPolicyControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PayPolicyService service;

    @MockitoBean
    private PayPolicyFormService formService;

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void accountantCanViewPolicyDetail() throws Exception {
        PayPolicy policy = new PayPolicy();
        policy.setId(5L);
        policy.setStaffType(StaffType.DRIVER);
        policy.setEffectiveFrom(LocalDate.of(2026, 12, 1));
        policy.setPerOrderAmount(new BigDecimal("15000"));
        policy.setPerTripAmount(new BigDecimal("50000"));

        PayPolicyListItem item = new PayPolicyListItem(
                policy, false, PolicyEffectivity.CURRENT,
                "—", "—", "—", "—", "—", "—",
                false, false, false,
                "", null, "", null,
                List.<PayPolicyAdjustmentRow>of()
        );
        when(service.getDetail(5L)).thenReturn(item);

        mvc.perform(get("/payroll/policies/5"))
                .andExpect(status().isOk())
                .andExpect(view().name("accountant/pages/pay-policy-detail"))
                .andExpect(model().attribute("item", item));
    }

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void missingPolicyRedirectsWithError() throws Exception {
        when(service.getDetail(999L)).thenThrow(new IllegalArgumentException("Pay policy not found."));

        mvc.perform(get("/payroll/policies/999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/payroll/policies"))
                .andExpect(flash().attribute("error", "Pay policy not found."));
    }

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void accountantCanOpenEditDialogOnDetailPageAndReturnToDetailAfterSave() throws Exception {
        PayPolicy policy = new PayPolicy();
        policy.setId(5L);
        policy.setStaffType(StaffType.DRIVER);
        policy.setEffectiveFrom(LocalDate.of(2026, 12, 30));
        policy.setPerOrderAmount(new BigDecimal("15000"));
        policy.setPerTripAmount(new BigDecimal("50000"));

        PayPolicyListItem item = new PayPolicyListItem(
                policy, false, PolicyEffectivity.UPCOMING,
                "—", "—", "—", "—", "—", "—",
                false, true, true,
                "", null, "", null,
                List.<PayPolicyAdjustmentRow>of()
        );
        PayPolicyForm form = new PayPolicyForm();
        form.setStaffType(StaffType.DRIVER);
        form.setEffectiveFrom(LocalDate.of(2026, 12, 30));
        form.setPerOrderAmount(new BigDecimal("15000"));
        form.setPerTripAmount(new BigDecimal("50000"));

        when(service.getDetail(5L)).thenReturn(item);
        when(service.openEndedPolicies()).thenReturn(List.of());
        when(formService.hasLegacyRules(policy)).thenReturn(false);
        when(formService.toForm(policy)).thenReturn(form);

        mvc.perform(get("/payroll/policies/5").param("edit", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("accountant/pages/pay-policy-detail"))
                .andExpect(model().attribute("editingId", 5L));

        mvc.perform(post("/payroll/policies/5")
                        .with(csrf())
                        .param("returnTo", "detail")
                        .param("staffType", "DRIVER")
                        .param("effectiveFrom", "2026-12-30")
                        .param("perOrderAmount", "15000")
                        .param("perTripAmount", "50000"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/payroll/policies/5"))
                .andExpect(flash().attribute("ok", "Pay policy updated."));
    }

    @Test
    @WithMockUser(roles = "SENDER")
    void nonAccountantCannotOpenPolicyDetail() throws Exception {
        mvc.perform(get("/payroll/policies/5")).andExpect(status().isForbidden());
    }
}

