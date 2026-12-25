package com.example.logistics.pricing.service;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.pricing.dto.QuoteRequest;
import com.example.logistics.pricing.dto.QuoteResponse;
import com.example.logistics.pricing.repository.*;
import com.example.logistics.sender.repository.PriceRateRepository;
import com.example.logistics.sender.service.SenderService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PricingServiceRequoteTest {
    private final SenderService senders = mock(SenderService.class);
    private final WardCatalogRepository wards = mock(WardCatalogRepository.class);
    private final PriceRateRepository rates = mock(PriceRateRepository.class);
    private final NetworkVersionRepository networks = mock(NetworkVersionRepository.class);
    private final ServiceAreaRepository areas = mock(ServiceAreaRepository.class);
    private final PricingService pricing = new PricingService(senders, wards, rates, mock(SurchargeRepository.class),
            mock(ContractScopeRepository.class), networks, areas);

    @Test
    void usesTheExpiredTableOfTheOrderAndItsContractCodLimit() {
        PricingZone zone = new PricingZone();
        zone.setId(1L);
        zone.setCode("Z");
        WardCatalog ward = new WardCatalog();
        ward.setId(2L);
        ward.setZone(zone);
        when(wards.findByCodeIgnoreCaseAndIsActiveTrue("W")).thenReturn(Optional.of(ward));
        NetworkVersion network = new NetworkVersion();
        network.setId(3L);
        when(networks.findFirstByStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromDescVersionNoDesc(any(), any()))
                .thenReturn(Optional.of(network));
        when(areas.findFirstByNetworkVersionIdAndWardId(3L, 2L)).thenReturn(Optional.of(new ServiceArea()));

        PriceTable old = new PriceTable();
        old.setId(9L);
        old.setCode("OLD");
        old.setStatus(PriceStatus.EXPIRED);
        old.setEffectiveFrom(LocalDate.now().minusYears(1));
        old.setEffectiveTo(LocalDate.now().minusDays(1));
        old.setVolumetricDivisor(5000);
        PriceRate rate = new PriceRate();
        rate.setFromZone(zone);
        rate.setToZone(zone);
        rate.setServiceType(ServiceType.STANDARD);
        rate.setWeightFromKg(BigDecimal.ZERO);
        rate.setWeightToKg(BigDecimal.TEN);
        rate.setBasePrice(new BigDecimal("18000"));
        when(rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(9L))
                .thenReturn(List.of(rate));

        ShipmentOrder order = new ShipmentOrder();
        order.setPriceTable(old);
        Contract contract = new Contract();
        contract.setCodLimitPerOrder(new BigDecimal("1000"));
        order.setContract(contract);

        QuoteResponse q = pricing.requote(order, request("1000"));
        assertThat(q.priceTable().code()).isEqualTo("OLD");
        assertThat(q.totalVnd()).isEqualTo(18000);
        assertThatThrownBy(() -> pricing.requote(order, request("1001")))
                .isInstanceOf(ApiException.class).hasMessageContaining("COD");
        verifyNoInteractions(senders); // không tra bảng giá hiện hành
    }

    private static QuoteRequest request(String cod) {
        return new QuoteRequest("W", "a", "W", "b", LocalDate.now(), null, ServiceType.STANDARD,
                List.of(new QuoteRequest.Item("GENERAL", 1, BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN,
                        BigDecimal.TEN, null)), Set.of(), new BigDecimal(cod));
    }
}
