package com.example.logistics.pricing.service;

import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.Surcharge;
import com.example.logistics.entities.enums.CalcType;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.entities.enums.SurchargeCondition;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.pricing.repository.PriceRateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class SurchargeServiceTest {
    @Mock private SurchargeRepository surcharges;
    @Mock private PriceTableRepository tables;
    @Mock private PriceRateRepository rates;

    private SurchargeService service;
    private PriceTable draft;

    @BeforeEach
    void setUp() {
        PriceTableService tableService = new PriceTableService(tables, rates, surcharges);
        service = new SurchargeService(surcharges, tableService);
        draft = new PriceTable();
        draft.setId(7L);
        draft.setStatus(PriceStatus.DRAFT);
        lenient().when(tables.findById(7L)).thenReturn(Optional.of(draft));
    }

    @Test
    void createNormalizesCodeAndConditionAndDefaultsToAlways() {
        when(surcharges.existsByPriceTableIdAndCodeIgnoreCase(7L, "REMOTE_FEE")).thenReturn(false);
        when(surcharges.save(any(Surcharge.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Surcharge created = service.create(7L, " remote_fee ", "Remote fee", CalcType.FIXED,
                new BigDecimal("1500.25"), "  ");

        assertThat(created.getPriceTable()).isSameAs(draft);
        assertThat(created.getCode()).isEqualTo("REMOTE_FEE");
        assertThat(created.getName()).isEqualTo("Remote fee");
        assertThat(created.getConditionType()).isEqualTo("ALWAYS");
        assertThat(created.getValue()).isEqualByComparingTo("1500.25");
    }

    @Test
    void createRejectsInvalidCodeDuplicateCodeAndPercentOverOneHundred() {
        assertThatThrownBy(() -> service.create(7L, "bad-code", "Fee", CalcType.FIXED,
                BigDecimal.ONE, "ALWAYS"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Code must");

        when(surcharges.existsByPriceTableIdAndCodeIgnoreCase(7L, "COD_FEE")).thenReturn(true);
        assertThatThrownBy(() -> service.create(7L, "COD_FEE", "Fee", CalcType.PERCENT,
                BigDecimal.TEN, "COD"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("already exists");

        when(surcharges.existsByPriceTableIdAndCodeIgnoreCase(7L, "BIG_FEE")).thenReturn(false);
        assertThatThrownBy(() -> service.create(7L, "BIG_FEE", "Fee", CalcType.PERCENT,
                new BigDecimal("100.01"), "ALWAYS"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("cannot exceed 100");
    }

    @Test
    void editOperationsRequireDraftAndToggleAndDeleteTheSelectedSurcharge() {
        Surcharge surcharge = surcharge("REMOTE_FEE", CalcType.FIXED, "4.126", "REMOTE_AREA", true);
        surcharge.setId(11L);
        surcharge.setPriceTable(draft);
        when(surcharges.findById(11L)).thenReturn(Optional.of(surcharge));

        service.toggleActive(7L, 11L);
        assertThat(surcharge.isActive()).isFalse();

        service.delete(7L, 11L);
        verify(surcharges).delete(surcharge);

        draft.setStatus(PriceStatus.ACTIVE);
        assertThatThrownBy(() -> service.toggleActive(7L, 11L))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("DRAFT");
    }

    @Test
    void calculateTotalUsesCodValueOnlyForCodPercentageAndShippingFeeForOtherPercentages() {
        Surcharge generalPercent = surcharge("GENERAL", CalcType.PERCENT, "10", "ALWAYS", true);
        Surcharge codPercent = surcharge("COD", CalcType.PERCENT, "5", "COD", true);
        Surcharge fragileFixed = surcharge("FRAGILE", CalcType.FIXED, "3.456", "FRAGILE", true);
        Surcharge remotePercent = surcharge("REMOTE", CalcType.PERCENT, "2.5", "REMOTE_AREA", true);
        when(surcharges.findByPriceTableIdAndIsActiveTrueOrderByCode(7L))
                .thenReturn(List.of(generalPercent, codPercent, fragileFixed, remotePercent));

        BigDecimal total = service.calculateTotal(7L, new BigDecimal("1000.00"), new BigDecimal("2500.00"),
                Set.of(SurchargeCondition.FRAGILE, SurchargeCondition.REMOTE_AREA));

        // 10% of shipping (100) + 5% of COD (125) + fragile fixed (3.46) + 2.5% of shipping (25).
        assertThat(total).isEqualByComparingTo("253.46");
    }

    @Test
    void calculateTotalSkipsCodWhenNoCodAndRejectsNegativeBases() {
        Surcharge codPercent = surcharge("COD", CalcType.PERCENT, "5", "COD", true);
        when(surcharges.findByPriceTableIdAndIsActiveTrueOrderByCode(7L)).thenReturn(List.of(codPercent));

        assertThat(service.calculateTotal(7L, new BigDecimal("1000"), BigDecimal.ZERO, Set.of()))
                .isEqualByComparingTo("0.00");
        assertThatThrownBy(() -> service.calculateTotal(7L, new BigDecimal("-1"), BigDecimal.ZERO, Set.of()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Shipping fee");
        assertThatThrownBy(() -> service.calculateTotal(7L, BigDecimal.ZERO, new BigDecimal("-1"), Set.of()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("COD amount");
    }

    private Surcharge surcharge(String code, CalcType type, String value, String condition, boolean active) {
        Surcharge surcharge = new Surcharge();
        surcharge.setCode(code);
        surcharge.setCalcType(type);
        surcharge.setValue(new BigDecimal(value));
        surcharge.setConditionType(condition);
        surcharge.setActive(active);
        return surcharge;
    }
}
