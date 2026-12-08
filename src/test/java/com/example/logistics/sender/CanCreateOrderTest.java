package com.example.logistics.sender;

import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.SenderAccount;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.CustomerStatus;
import com.example.logistics.sender.service.SenderService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CanCreateOrderTest {
    private final LocalDate today = LocalDate.of(2026, 6, 15);

    private SenderAccount sender(CustomerStatus status, LocalDate end) {
        Customer customer = new Customer();
        customer.setStatus(status);
        Contract contract = new Contract();
        contract.setStatus(ContractStatus.ACTIVE);
        contract.setStartDate(today.minusDays(30));
        contract.setEndDate(end);
        SenderAccount s = new SenderAccount();
        s.setCustomer(customer);
        s.setContract(contract);
        return s;
    }

    @Test
    void onlyActiveCustomerWithRunningContractCanOrder() {
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.ACTIVE, today), today)).isTrue();
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.ACTIVE, today.minusDays(1)), today)).isFalse();
        assertThat(SenderService.canCreateOrder(sender(CustomerStatus.SUSPENDED, null), today)).isFalse();
    }
}
