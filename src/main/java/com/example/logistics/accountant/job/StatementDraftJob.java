package com.example.logistics.accountant.job;

import com.example.logistics.accountant.exception.StatementDraftException;
import com.example.logistics.accountant.repository.ContractRepository;
import com.example.logistics.accountant.service.StatementDraftService;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.enums.ContractStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class StatementDraftJob {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ContractRepository contracts;
    private final StatementDraftService statements;

    /** Creates the latest ended reconciliation draft for each eligible active sender contract. */
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "${accountant.reconciliation.draft-cron:0 5 0 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void createEndedCycleDrafts() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        List<Contract> activeContracts = contracts.findStartedByStatus(ContractStatus.ACTIVE, today);
        int createdCount = 0;
        for (Contract contract : activeContracts) {
            try {
                statements.create(contract.getCustomer().getId(), contract.getId());
                createdCount++;
            } catch (StatementDraftException ex) {
                log.debug("No reconciliation draft created for contract {}: {}", contract.getContractNo(), ex.getMessage());
            } catch (RuntimeException ex) {
                log.error("Could not create reconciliation draft for contract {}", contract.getContractNo(), ex);
            }
        }
        log.info("Reconciliation draft run finished; created {} draft(s) from {} active contract(s)",
                createdCount, activeContracts.size());
    }
}
