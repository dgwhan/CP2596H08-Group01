package com.example.logistics.accountant.job;

import com.example.logistics.accountant.repository.ContractRepository;
import com.example.logistics.accountant.service.StatementDraftService;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.ContractStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatementDraftJobTest {
    @Mock private ContractRepository contracts;
    @Mock private StatementDraftService statements;
    @InjectMocks private StatementDraftJob job;

    @Test
    void asksDraftServiceToCreateForEveryStartedActiveContract() {
        Customer sender = new Customer();
        sender.setId(17L);
        Contract contract = new Contract();
        contract.setId(24L);
        contract.setCustomer(sender);
        when(contracts.findStartedByStatus(org.mockito.ArgumentMatchers.eq(ContractStatus.ACTIVE),
                org.mockito.ArgumentMatchers.any())).thenReturn(List.of(contract));

        job.createEndedCycleDrafts();

        verify(statements).create(17L, 24L);
    }
}
