package com.example.logistics.sender;

import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.common.audit.AuditLogRepository;
import com.example.logistics.entities.BankAccount;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.sender.controller.SenderController;
import com.example.logistics.sender.repository.ContractAppendixRepository;
import com.example.logistics.sender.repository.PickupAddressRepository;
import com.example.logistics.sender.repository.PriceRateRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SenderController.class)
@Import(SecurityConfig.class)
@WithMockUser(username = "me@test", roles = "SENDER")
class ProfilePageTest {
    @Autowired MockMvc mvc;
    @MockitoBean SenderService senders;
    @MockitoBean SenderDashboardService dashboards;
    @MockitoBean ContractAppendixRepository appendices;
    @MockitoBean PriceRateRepository rates;
    @MockitoBean SurchargeRepository surcharges;
    @MockitoBean AuditLogRepository audits;
    @MockitoBean PickupAddressRepository addresses;

    @Test
    void bankFormShowsWithAndWithoutCurrentAccount() throws Exception {
        Customer s = new Customer();
        s.setId(1L);
        s.setCustomerType(CustomerType.INDIVIDUAL);
        when(senders.current("me@test")).thenReturn(s);
        mvc.perform(get("/sender/profile")).andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/sender/bank-account\"")));

        BankAccount b = new BankAccount();
        b.setBankName("ACB");
        b.setAccountNumber("222222");
        b.setAccountHolder("LE CHAU");
        s.setBankAccount(b);
        mvc.perform(get("/sender/profile")).andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"222222\"")));
    }

    @Test
    void bankFormSavesRightAway() throws Exception {
        mvc.perform(post("/sender/bank-account").with(csrf()).param("bankName", "ACB")
                        .param("accountNumber", "222222").param("accountHolder", "LE CHAU"))
                .andExpect(redirectedUrl("/sender/profile"));
        verify(senders).updateBankAccount("me@test", "ACB", "222222", "LE CHAU");
    }
}
