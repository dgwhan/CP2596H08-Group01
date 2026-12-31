package com.example.logistics.sender;

import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.CustomerStatus;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.pricing.repository.ContractScopeRepository;
import com.example.logistics.pricing.repository.NetworkVersionRepository;
import com.example.logistics.pricing.repository.PriceRateRepository;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.pricing.repository.ServiceAreaRepository;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.pricing.service.PricingService;
import com.example.logistics.sender.service.SenderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CanCreateOrderTest {
    private final LocalDate today = LocalDate.of(2026, 6, 15);
    private final PriceTableRepository priceTables = mock(PriceTableRepository.class);
    private final PricingService service = new PricingService(priceTables, mock(WardCatalogRepository.class),
            mock(PriceRateRepository.class), mock(SurchargeRepository.class), mock(ContractScopeRepository.class),
            mock(NetworkVersionRepository.class), mock(ServiceAreaRepository.class), mock(FleetHubRepository.class));
    private final PriceTable publicTable = new PriceTable();
    private final PriceTable contractTable = new PriceTable();

    @BeforeEach
    void setUp() {
        contractTable.setStatus(PriceStatus.ACTIVE);
        contractTable.setEffectiveFrom(today.minusDays(30));
    }

    private Customer sender(CustomerStatus status, LocalDate end) {
        Customer customer = new Customer();
        customer.setStatus(status);
        if (end != null) {
            Contract contract = new Contract();
            contract.setStatus(ContractStatus.ACTIVE);
            contract.setStartDate(today.minusDays(30));
            contract.setEndDate(end);
            contract.setPriceTable(contractTable);
            customer.setContract(contract);
        }
        return customer;
    }

    @Test
    void contractIsOptionalOnlySuspendedOrUnverifiedCustomerIsBlocked() {
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.ACTIVE, null))).isTrue();
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.ACTIVE, today.minusDays(1)))).isTrue();
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.SUSPENDED, null))).isFalse();
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.PENDING, null))).isFalse();
    }

    @Test
    void contractSenderUsesOnlyContractPricingAndNoContractSenderUsesPublicPrice() {
        when(priceTables.findPublic(PriceStatus.ACTIVE, today)).thenReturn(Optional.of(publicTable));

        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, today), today)).contains(contractTable);
        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, today.minusDays(1)), today)).isEmpty();
        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, null), today)).contains(publicTable);
    }

    @Test
    void contractTableThatIsNotInEffectGivesNoPrices() {
        when(priceTables.findPublic(PriceStatus.ACTIVE, today)).thenReturn(Optional.of(publicTable));
        contractTable.setStatus(PriceStatus.EXPIRED);
        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, today), today)).isEmpty();
        contractTable.setStatus(PriceStatus.ACTIVE);
        contractTable.setEffectiveTo(today.minusDays(1));
        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, today), today)).isEmpty();
    }

    @Test
    void noPublicTableMeansNoPrices() {
        when(priceTables.findPublic(PriceStatus.ACTIVE, today)).thenReturn(Optional.empty());
        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, null), today)).isEmpty();
    }
}
