package com.example.logistics.sender;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.SenderAccount;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.CustomerStatus;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.sender.repository.SenderAccountRepository;
import com.example.logistics.sender.service.SenderService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CanCreateOrderTest {
    private final LocalDate today = LocalDate.of(2026, 6, 15);
    private final PriceTableRepository priceTables = mock(PriceTableRepository.class);
    private final SenderService service = new SenderService(
            mock(SenderAccountRepository.class), mock(UserAccountRepository.class), mock(AuditService.class), priceTables);
    private final PriceTable publicTable = new PriceTable();
    private final PriceTable contractTable = new PriceTable();

    private SenderAccount sender(CustomerStatus status, LocalDate end) {
        Customer customer = new Customer();
        customer.setStatus(status);
        SenderAccount s = new SenderAccount();
        s.setCustomer(customer);
        if (end != null) {
            Contract contract = new Contract();
            contract.setStatus(ContractStatus.ACTIVE);
            contract.setStartDate(today.minusDays(30));
            contract.setEndDate(end);
            contract.setPriceTable(contractTable);
            s.setContract(contract);
        }
        return s;
    }

    @Test
    void contractIsOptionalOnlySuspendedOrUnverifiedCustomerIsBlocked() {
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.ACTIVE, null))).isTrue();
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.ACTIVE, today.minusDays(1)))).isTrue();
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.SUSPENDED, null))).isFalse();
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.PENDING, null))).isFalse();
    }

    @Test
    void runningContractUsesItsTableOtherwisePublicTable() {
        when(priceTables.findPublic(PriceStatus.ACTIVE, today)).thenReturn(Optional.of(publicTable));

        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, today), today)).contains(contractTable);
        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, today.minusDays(1)), today)).contains(publicTable);
        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, null), today)).contains(publicTable);
    }

    @Test
    void noPublicTableMeansNoPrices() {
        when(priceTables.findPublic(PriceStatus.ACTIVE, today)).thenReturn(Optional.empty());
        assertThat(service.priceTable(sender(CustomerStatus.ACTIVE, null), today)).isEmpty();
    }
}
