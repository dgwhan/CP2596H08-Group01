package com.example.logistics.accountant.service;

import com.example.logistics.accountant.exception.StatementDraftException;
import com.example.logistics.accountant.repository.ArCustomerRepository;
import com.example.logistics.accountant.repository.ContractRepository;
import com.example.logistics.accountant.repository.CodCollectionRepository;
import com.example.logistics.accountant.repository.ReconciliationStatementRepository;
import com.example.logistics.accountant.repository.StatementLineRepository;
import com.example.logistics.accountant.repository.StatementSourceRepository;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.enums.BillingCycle;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.StatementStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatementDraftServiceTest {
    @Mock private ReconciliationStatementRepository statements;
    @Mock private StatementLineRepository lines;
    @Mock private CodCollectionRepository codCollections;
    @Mock private StatementSourceRepository sourceOrders;
    @Mock private OrderFeeLineRepository orderFees;
    @Mock private ContractRepository contracts;
    @Mock private ArCustomerRepository customers;
    @InjectMocks private StatementDraftService service;

    @Test
    void validatesContractInsteadOfBlockingOnAnotherDraftForSender() {
        Customer sender = new Customer();
        sender.setId(11L);
        sender.setCustomerType(CustomerType.BUSINESS);
        when(customers.findById(11L)).thenReturn(Optional.of(sender));
        when(contracts.findWithCustomerById(21L)).thenReturn(Optional.empty());

        assertThrows(StatementDraftException.class, () -> service.create(11L, 21L));
        verify(contracts).findWithCustomerById(21L);
        verify(lines, org.mockito.Mockito.never()).saveAll(org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void preventsCreatingAnotherDraftForTheSameSender() {
        Customer sender = new Customer();
        sender.setId(11L);
        sender.setCustomerType(CustomerType.BUSINESS);
        Contract contract = new Contract();
        contract.setId(21L);
        contract.setCustomer(sender);
        contract.setStatus(ContractStatus.ACTIVE);
        contract.setReconCycle(BillingCycle.MONTHLY);
        contract.setStartDate(LocalDate.of(2026, 1, 1));
        when(customers.findById(11L)).thenReturn(Optional.of(sender));
        when(contracts.findWithCustomerById(21L)).thenReturn(Optional.of(contract));
        when(customers.lockById(11L)).thenReturn(Optional.of(sender));
        when(statements.existsByCustomerIdAndStatus(11L, StatementStatus.DRAFT)).thenReturn(true);

        assertThrows(StatementDraftException.class, () -> service.create(11L, 21L));
        verify(statements, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void allowsPersonalSenderWithAnActiveReconciliationContract() {
        Customer sender = new Customer();
        sender.setId(12L);
        sender.setCustomerType(CustomerType.INDIVIDUAL);
        Contract contract = new Contract();
        contract.setId(22L);
        contract.setCustomer(sender);
        contract.setStatus(ContractStatus.ACTIVE);
        contract.setReconCycle(BillingCycle.MONTHLY);
        contract.setStartDate(LocalDate.of(2020, 1, 1));
        when(customers.findById(12L)).thenReturn(Optional.of(sender));
        when(contracts.findWithCustomerById(22L)).thenReturn(Optional.of(contract));
        when(statements.findLatestForContract(eq(22L), eq(java.util.List.of(
                StatementStatus.CLOSED, StatementStatus.PAID)), eq(org.springframework.data.domain.PageRequest.of(0, 1))))
                .thenReturn(java.util.List.of());

        var suggested = service.suggest(12L, 22L);

        assertEquals(22L, suggested.contract().getId());
        assertEquals(LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).minusMonths(1)
                .withDayOfMonth(1), suggested.periodFrom());
    }
}
