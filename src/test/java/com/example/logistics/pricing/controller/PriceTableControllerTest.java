package com.example.logistics.pricing.controller;

import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.pricing.repository.PricingZoneRepository;
import com.example.logistics.pricing.service.PriceImportService;
import com.example.logistics.pricing.service.PriceRateService;
import com.example.logistics.pricing.service.PriceTableService;
import com.example.logistics.pricing.service.SurchargeService;
import com.example.logistics.pricing.excel.PriceTemplateWriter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(PriceTableController.class)
@Import(SecurityConfig.class)
class PriceTableControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PriceTableService tables;

    @MockitoBean
    private PriceRateService rates;

    @MockitoBean
    private PricingZoneRepository zones;

    @MockitoBean
    private PriceImportService importService;

    @MockitoBean
    private PriceTemplateWriter templateWriter;

    @MockitoBean
    private SurchargeService surcharges;

    @Test
    @WithMockUser(roles = "ACCOUNTANT")
    void accountantCanViewPriceTablesAndDetail() throws Exception {
        PriceTable table = new PriceTable();
        table.setId(1L);
        table.setCode("PT-2026");
        table.setName("Standard 2026");
        table.setStatus(PriceStatus.DRAFT);
        table.setEffectiveFrom(LocalDate.of(2026, 1, 1));
        table.setVolumetricDivisor(6000);

        when(tables.listAll()).thenReturn(List.of(table));
        when(tables.getById(1L)).thenReturn(table);
        when(rates.listByTable(1L)).thenReturn(List.of());
        when(zones.findAllByOrderByCodeAsc()).thenReturn(List.of());
        when(surcharges.listByTable(1L)).thenReturn(List.of());

        mvc.perform(get("/price-table-list"))
                .andExpect(status().isOk())
                .andExpect(view().name("accountant/pages/price-table-list"));

        mvc.perform(get("/price-table-list/1"))
                .andExpect(status().isOk())
                .andExpect(view().name("accountant/pages/price-rate-list"));
    }

    @Test
    @WithMockUser(roles = "SENDER")
    void nonAccountantCannotOpenPriceTables() throws Exception {
        mvc.perform(get("/price-table-list")).andExpect(status().isForbidden());
    }
}
