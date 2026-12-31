package com.example.logistics.pricing.service;

import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.pricing.repository.PriceRateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PriceTableServiceTest {
    @Mock private PriceTableRepository tables;
    @Mock private PriceRateRepository rates;
    @Mock private SurchargeRepository surcharges;

    private PriceTableService service;

    @BeforeEach
    void setUp() {
        service = new PriceTableService(tables, rates, surcharges);
    }

    @Test
    void createTrimsFieldsNormalizesCodeAndCreatesDraft() {
        when(tables.existsByCodeIgnoreCase("PT-01")).thenReturn(false);
        when(tables.save(any(PriceTable.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PriceTable created = service.create(" pt-01 ", "  Standard  ", LocalDate.of(2026, 1, 1), null, 6000);

        assertThat(created.getCode()).isEqualTo("PT-01");
        assertThat(created.getName()).isEqualTo("Standard");
        assertThat(created.getStatus()).isEqualTo(PriceStatus.DRAFT);
        assertThat(created.getEffectiveTo()).isNull();
    }

    @Test
    void createRejectsDuplicateCodeAndInvalidPeriod() {
        when(tables.existsByCodeIgnoreCase("PT-01")).thenReturn(true);
        assertThatThrownBy(() -> service.create("pt-01", "Standard", LocalDate.of(2026, 1, 1), null, 6000))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("already exists");

        assertThatThrownBy(() -> service.create("PT-02", "Standard", LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 1, 1), 6000))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("must not be before");
    }

    @Test
    void activateRequiresRatesAndLeavesOtherActiveTablesAvailable() {
        PriceTable draft = table(1L, "DRAFT");
        PriceTable active = table(2L, "ACTIVE");
        when(tables.findById(1L)).thenReturn(Optional.of(draft));
        PriceRate rate = new PriceRate();
        rate.setWeightFromKg(java.math.BigDecimal.ZERO);
        rate.setWeightToKg(new java.math.BigDecimal("2.000"));
        rate.setBasePrice(new java.math.BigDecimal("25000"));
        when(rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(1L))
                .thenReturn(List.of(rate));
        service.activate(1L);

        assertThat(draft.getStatus()).isEqualTo(PriceStatus.ACTIVE);
        assertThat(active.getStatus()).isEqualTo(PriceStatus.ACTIVE);
    }

    @Test
    void activateRejectsEmptyTableAndExpiredCannotBeExpiredAgain() {
        PriceTable emptyDraft = table(1L, "DRAFT");
        when(tables.findById(1L)).thenReturn(Optional.of(emptyDraft));
        assertThatThrownBy(() -> service.activate(1L))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at least one rate");

        when(tables.findById(2L)).thenReturn(Optional.of(table(2L, "EXPIRED")));
        assertThatThrownBy(() -> service.expire(2L))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Only ACTIVE");
    }

    @Test
    void deleteRemovesChildRatesAndSurchargesBeforeDraftTable() {
        when(tables.findById(3L)).thenReturn(Optional.of(table(3L, "DRAFT")));

        service.delete(3L);

        InOrder order = inOrder(rates, surcharges, tables);
        order.verify(rates).deleteByPriceTableId(3L);
        order.verify(surcharges).deleteByPriceTableId(3L);
        order.verify(tables).delete(any(PriceTable.class));
    }

    @Test
    void duplicateClonesRatesIntoANewDraftAndChoosesUnusedCode() {
        PriceTable source = table(10L, "ACTIVE");
        source.setCode("PT-2026");
        source.setName("Standard 2026");
        source.setEffectiveFrom(LocalDate.of(2026, 1, 1));
        source.setVolumetricDivisor(6000);
        PriceRate sourceRate = new PriceRate();
        sourceRate.setBasePrice(new java.math.BigDecimal("25000"));
        sourceRate.setExtraPricePerKg(new java.math.BigDecimal("1200"));
        when(tables.findById(10L)).thenReturn(Optional.of(source));
        when(tables.existsByCodeIgnoreCase("PT-2026-COPY")).thenReturn(true);
        when(tables.existsByCodeIgnoreCase("PT-2026-V2")).thenReturn(false);
        when(tables.save(any(PriceTable.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(10L))
                .thenReturn(List.of(sourceRate));
        when(rates.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        PriceTable copy = service.duplicate(10L);

        assertThat(copy.getCode()).isEqualTo("PT-2026-V2");
        assertThat(copy.getName()).isEqualTo("Standard 2026 (Copy)");
        assertThat(copy.getStatus()).isEqualTo(PriceStatus.DRAFT);
        verify(rates).saveAll(anyList());
    }

    private PriceTable table(Long id, String status) {
        PriceTable table = new PriceTable();
        table.setId(id);
        table.setCode("PT-" + id);
        table.setName("Table " + id);
        table.setStatus(PriceStatus.valueOf(status));
        table.setEffectiveFrom(LocalDate.of(2026, 1, 1));
        table.setVolumetricDivisor(6000);
        return table;
    }
}
