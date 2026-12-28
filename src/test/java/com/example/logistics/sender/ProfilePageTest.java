package com.example.logistics.sender;

import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.common.audit.AuditLogRepository;
import com.example.logistics.entities.BankAccount;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.pricing.service.PricingService;
import com.example.logistics.sender.controller.SenderController;
import com.example.logistics.sender.repository.ContractAppendixRepository;
import com.example.logistics.sender.repository.PickupAddressRepository;
import com.example.logistics.pricing.repository.PriceRateRepository;
import com.example.logistics.sender.service.ChangeRequestService;
import com.example.logistics.sender.service.SenderDashboardService;
import com.example.logistics.sender.service.SenderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SenderController.class)
@Import(SecurityConfig.class)
@WithMockUser(username = "me@test", roles = "SENDER")
class ProfilePageTest {
    @Autowired MockMvc mvc;
    @MockitoBean SenderService senders;
    @MockitoBean PricingService pricing;
    @MockitoBean ChangeRequestService changeRequests;
    @MockitoBean SenderDashboardService dashboards;
    @MockitoBean ContractAppendixRepository appendices;
    @MockitoBean PriceRateRepository rates;
    @MockitoBean SurchargeRepository surcharges;
    @MockitoBean AuditLogRepository audits;
    @MockitoBean PickupAddressRepository addresses;

    @Test
    void sensitiveDataIsReadOnlyHereAndTheHoldIsShown() throws Exception {
        BankAccount b = new BankAccount();
        b.setBankName("ACB");
        b.setAccountNumber("222222");
        b.setAccountHolder("LE CHAU");
        Customer s = new Customer();
        s.setId(1L);
        s.setCustomerType(CustomerType.INDIVIDUAL);
        s.setBankAccount(b);
        when(senders.current("me@test")).thenReturn(s);

        mvc.perform(get("/sender/profile")).andExpect(status().isOk())
                .andExpect(content().string(containsString("ACB - 222222 - LE CHAU")))
                .andExpect(content().string(not(containsString("name=\"accountNumber\""))))
                .andExpect(content().string(not(containsString("payouts are on hold"))));

        when(changeRequests.isPayoutOnHold(1L)).thenReturn(true);
        mvc.perform(get("/sender/profile")).andExpect(content().string(containsString("payouts are on hold")));
        mvc.perform(post("/sender/bank-account").with(csrf()).param("accountNumber", "1")).andExpect(status().isNotFound());
    }
}
