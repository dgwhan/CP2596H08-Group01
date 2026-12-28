package com.example.logistics.pricing.service;

import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.PricingZone;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.pricing.repository.PricingZoneRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class PriceRateServiceTest {
    @Mock private PriceRateRepository rates;
    @Mock private PricingZoneRepository zones;
    @Mock private PriceTableRepository tables;
    @Mock private SurchargeRepository surcharges;

    private PriceRateService service;
    private PriceTable draft;
    private PricingZone from;
    private PricingZone to;

    @BeforeEach
    void setUp() {
        PriceTableService tableService = new PriceTableService(tables, rates, surcharges);
        service = new PriceRateService(rates, zones, tableService);
        draft = new PriceTable();
        draft.setId(1L);
        draft.setStatus(PriceStatus.DRAFT);
        from = zone(1L);
        to = zone(2L);
        lenient().when(tables.findById(1L)).thenReturn(Optional.of(draft));
        lenient().when(zones.findById(1L)).thenReturn(Optional.of(from));
        lenient().when(zones.findById(2L)).thenReturn(Optional.of(to));
        lenient().when(rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(1L))
                .thenReturn(List.of());
    }

    @Test
    void createPersistsRateForDraftTable() {
        when(rates.save(any(PriceRate.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PriceRate created = service.create(1L, 1L, 2L, ServiceType.STANDARD,
                decimal("0"), decimal("1"), decimal("25000"), decimal("1200"));

        assertThat(created.getPriceTable()).isSameAs(draft);
        assertThat(created.getFromZone()).isSameAs(from);
        assertThat(created.getToZone()).isSameAs(to);
        assertThat(created.getServiceType()).isEqualTo(ServiceType.STANDARD);
        assertThat(created.getBasePrice()).isEqualByComparingTo("25000");
        assertThat(created.getExtraPricePerKg()).isEqualByComparingTo("1200");
    }

    @Test
    void adjacentWeightBandsAreAllowedButOverlappingBandIsRejected() {
        PriceRate existing = rate(from, to, ServiceType.STANDARD, "0", "1");
        when(rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(1L))
                .thenReturn(List.of(existing));
        when(rates.save(any(PriceRate.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(1L, 1L, 2L, ServiceType.STANDARD,
                decimal("1"), decimal("2"), decimal("30000"), null);
        verify(rates).save(any(PriceRate.class));

        assertThatThrownBy(() -> service.create(1L, 1L, 2L, ServiceType.STANDARD,
                decimal("0.5"), decimal("1.5"), decimal("30000"), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("overlaps");
    }

    @Test
    void overlappingBandOnAnotherRouteOrServiceIsAllowed() {
        PriceRate differentService = rate(from, to, ServiceType.EXPRESS, "0", "2");
        when(rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(1L))
                .thenReturn(List.of(differentService));
        when(rates.save(any(PriceRate.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(1L, 1L, 2L, ServiceType.STANDARD,
                decimal("0.5"), decimal("1.5"), decimal("30000"), null);

        verify(rates).save(any(PriceRate.class));
    }

    @Test
    void invalidWeightAndPublishedTableAreRejectedBeforeSaving() {
        assertThatThrownBy(() -> service.create(1L, 1L, 2L, ServiceType.STANDARD,
                decimal("2"), decimal("1"), decimal("25000"), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("greater than");
        verify(rates, never()).save(any(PriceRate.class));

        draft.setStatus(PriceStatus.ACTIVE);
        assertThatThrownBy(() -> service.create(1L, 1L, 2L, ServiceType.STANDARD,
                decimal("0"), decimal("1"), decimal("25000"), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("DRAFT");
    }

    @Test
    void updateRequiresRateIdAndOwnershipCheckRejectsForeignRate() {
        assertThatThrownBy(() -> service.update(1L, null, 1L, 2L, ServiceType.STANDARD,
                decimal("0"), decimal("1"), decimal("25000"), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("id is required");

        PriceTable other = new PriceTable();
        other.setId(2L);
        PriceRate foreign = rate(from, to, ServiceType.STANDARD, "0", "1");
        foreign.setId(8L);
        foreign.setPriceTable(other);
        when(rates.findById(8L)).thenReturn(Optional.of(foreign));
        assertThatThrownBy(() -> service.getById(1L, 8L))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("does not belong");
    }

    private PricingZone zone(Long id) {
        PricingZone zone = new PricingZone();
        zone.setId(id);
        return zone;
    }

    private PriceRate rate(PricingZone from, PricingZone to, ServiceType serviceType, String start, String end) {
        PriceRate rate = new PriceRate();
        rate.setFromZone(from);
        rate.setToZone(to);
        rate.setServiceType(serviceType);
        rate.setWeightFromKg(decimal(start));
        rate.setWeightToKg(decimal(end));
        rate.setBasePrice(decimal("25000"));
        return rate;
    }

    private BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
