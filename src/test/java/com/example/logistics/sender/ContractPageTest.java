package com.example.logistics.sender;

import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.common.audit.AuditLogRepository;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.AppendixStatus;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.sender.controller.SenderController;
import com.example.logistics.sender.repository.ContractAppendixRepository;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;

@WebMvcTest(SenderController.class)
@Import(SecurityConfig.class)
@WithMockUser(username = "me@test", roles = "SENDER")
class ContractPageTest {
    private final LocalDate today = LocalDate.now();
    @Autowired MockMvc mvc;
    @MockitoBean SenderService senders;
    @MockitoBean SenderDashboardService dashboards;
    @MockitoBean ContractAppendixRepository appendices;
    @MockitoBean PriceRateRepository rates;
    @MockitoBean SurchargeRepository surcharges;
    @MockitoBean AuditLogRepository audits;

    @Test
    void runningContractSeparatesAppendicesInEffect() throws Exception {
        ContractAppendix now = appendix("PL-NOW", AppendixStatus.ACTIVE, today, today);
        ContractAppendix past = appendix("PL-PAST", AppendixStatus.ACTIVE, today.minusDays(9), today.minusDays(1));
        ContractAppendix future = appendix("PL-NEXT", AppendixStatus.ACTIVE, today.plusDays(1), null);
        ContractAppendix cancelled = appendix("PL-OFF", AppendixStatus.CANCELLED, today, null);
        given(today.plusDays(1), now, past, future, cancelled);

        mvc.perform(get("/sender/contract"))
                .andExpect(model().attribute("inEffect", List.of(now)))
                .andExpect(model().attribute("otherAppendices", List.of(past, future, cancelled)))
                .andExpect(content().string(containsString("from your contract")))
                .andExpect(content().string(containsString("5000")));
    }

    @Test
    void expiredContractHasNoTermsInEffect() throws Exception {
        ContractAppendix a = appendix("PL-NOW", AppendixStatus.ACTIVE, today.minusDays(9), null);
        given(today.minusDays(1), a);

        mvc.perform(get("/sender/contract"))
                .andExpect(model().attribute("inEffect", List.of()))
                .andExpect(content().string(containsString("standard public prices apply")))
                .andExpect(content().string(containsString("Past terms")))
                .andExpect(content().string(not(containsString("Terms in effect"))));
    }

    @Test
    void senderWithoutContractSeesPublicPrices() throws Exception {
        Customer s = new Customer();
        when(senders.current("me@test")).thenReturn(s);
        when(senders.priceTable(any(), any())).thenReturn(Optional.of(table()));

        mvc.perform(get("/sender/contract"))
                .andExpect(content().string(containsString("You have no contract")))
                .andExpect(content().string(containsString("standard public prices")));
    }

    private void given(LocalDate end, ContractAppendix... list) {
        Contract c = new Contract();
        c.setId(1L);
        c.setContractNo("HD-1");
        c.setStatus(ContractStatus.ACTIVE);
        c.setStartDate(today.minusDays(30));
        c.setEndDate(end);
        c.setNote("Main terms");
        c.setPriceTable(table());
        Customer s = new Customer();
        s.setContract(c);
        when(senders.current("me@test")).thenReturn(s);
        when(senders.priceTable(any(), any())).thenReturn(Optional.of(table()));
        when(appendices.findByContractIdAndStatusNotOrderByEffectiveFromDesc(1L, AppendixStatus.DRAFT))
                .thenReturn(List.of(list));
    }

    private static PriceTable table() {
        PriceTable t = new PriceTable();
        t.setId(1L);
        t.setCode("PT");
        t.setName("Prices");
        t.setEffectiveFrom(LocalDate.of(2026, 1, 1));
        t.setVolumetricDivisor(5000);
        return t;
    }

    private static ContractAppendix appendix(String no, AppendixStatus status, LocalDate from, LocalDate to) {
        ContractAppendix a = new ContractAppendix();
        a.setAppendixNo(no);
        a.setStatus(status);
        a.setEffectiveFrom(from);
        a.setEffectiveTo(to);
        return a;
    }
}
