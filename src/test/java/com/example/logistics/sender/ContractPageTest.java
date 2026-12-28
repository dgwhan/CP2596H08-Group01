package com.example.logistics.sender;

import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.common.audit.AuditLogRepository;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.AppendixStatus;
import com.example.logistics.entities.enums.CalcType;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.pricing.repository.PriceRateRepository;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.pricing.service.PricingService;
import com.example.logistics.sender.controller.SenderController;
import com.example.logistics.sender.repository.ContractAppendixRepository;
import com.example.logistics.sender.repository.PickupAddressRepository;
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

import java.math.BigDecimal;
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
    @MockitoBean PricingService pricing;
    @MockitoBean ChangeRequestService changeRequests;
    @MockitoBean SenderDashboardService dashboards;
    @MockitoBean ContractAppendixRepository appendices;
    @MockitoBean PriceRateRepository rates;
    @MockitoBean SurchargeRepository surcharges;
    @MockitoBean AuditLogRepository audits;
    @MockitoBean PickupAddressRepository addresses;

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
                .andExpect(content().string(containsString("From your contract HD-1")))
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
        when(pricing.priceTable(any(), any())).thenReturn(Optional.of(table()));

        mvc.perform(get("/sender/contract"))
                .andExpect(content().string(containsString("You have no contract")))
                .andExpect(content().string(containsString("Standard public prices")));
    }

    @Test
    void contractPricesThatStoppedAreNotShown() throws Exception {
        given(today.plusDays(1));
        when(pricing.priceTable(any(), any())).thenReturn(Optional.empty());

        mvc.perform(get("/sender/contract"))
                .andExpect(content().string(containsString("contract are not in effect right now")))
                .andExpect(content().string(not(containsString("Surcharges added"))));
    }

    @Test
    void gridStartsAtTheDefaultPickupZoneAndFollowsTheChosenService() throws Exception {
        given(today.plusDays(1));
        PricingZone north = zone(1L, "North");
        PricingZone south = zone(6L, "South");
        when(rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(1L)).thenReturn(List.of(
                rate(north, south, ServiceType.STANDARD, "35000"), rate(south, north, ServiceType.STANDARD, "36000"),
                rate(south, north, ServiceType.EXPRESS, "50000")));
        WardCatalog ward = new WardCatalog();
        ward.setZone(south);
        PickupAddress address = new PickupAddress();
        address.setWard(ward);
        address.setDefault(true);
        when(addresses.findByCustomerIdOrderByIsDefaultDescIdAsc(any())).thenReturn(List.of(address));
        Surcharge cod = new Surcharge();
        cod.setName("COD fee");
        cod.setCalcType(CalcType.PERCENT);
        cod.setValue(new BigDecimal("1.5000"));
        cod.setConditionType("COD");
        when(surcharges.findByPriceTableIdAndIsActiveTrueOrderByCode(1L)).thenReturn(List.of(cod));

        mvc.perform(get("/sender/contract"))
                .andExpect(content().string(containsString("36,000")))
                .andExpect(content().string(not(containsString("35,000"))))
                .andExpect(content().string(containsString("1.5%")))
                .andExpect(content().string(containsString("of the COD amount")));
        mvc.perform(get("/sender/contract?from=6&service=EXPRESS"))
                .andExpect(content().string(containsString("50,000")))
                .andExpect(content().string(not(containsString("36,000"))));
        mvc.perform(get("/sender/contract?from=1")).andExpect(content().string(containsString("35,000")));
    }

    private static PricingZone zone(Long id, String name) {
        PricingZone z = new PricingZone();
        z.setId(id);
        z.setName(name);
        return z;
    }

    private static PriceRate rate(PricingZone from, PricingZone to, ServiceType service, String price) {
        PriceRate r = new PriceRate();
        r.setFromZone(from);
        r.setToZone(to);
        r.setServiceType(service);
        r.setWeightFromKg(BigDecimal.ZERO);
        r.setWeightToKg(new BigDecimal("2.000"));
        r.setBasePrice(new BigDecimal(price));
        return r;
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
        when(pricing.priceTable(any(), any())).thenReturn(Optional.of(table()));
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
