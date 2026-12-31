package com.example.logistics.pricing.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.pricing.repository.ContractPriceRepository;
import com.example.logistics.pricing.repository.PriceTableRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ContractPriceScheduleService {
    private final ContractPriceRepository contracts;
    private final PriceTableRepository tables;
    private final UserAccountRepository users;

    public record PriceImpact(String contractNo, String senderName, String nextPrice, String impact) {}

    @Transactional(readOnly = true)
    public List<Contract> listContracts() {
        return contracts.findAllByOrderByContractNoAsc();
    }

    @Transactional(readOnly = true)
    public Page<Contract> searchContracts(String query, ContractStatus status, int page, int size) {
        String q = query == null ? "" : query.trim();
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(size, 1), 100);
        PageRequest pageable = PageRequest.of(safePage, safeSize);
        if (status == null) {
            return contracts.findPageByQuery(q, pageable);
        }
        return contracts.findPageByQueryAndStatus(q, status, pageable);
    }

    @Transactional(readOnly = true)
    public Contract getContract(Long id) {
        return contracts.findWithPriceScheduleById(id)
                .orElseThrow(() -> new IllegalArgumentException("Contract not found."));
    }

    @Transactional
    public void saveNextDraft(Long contractId, Long tableId, LocalDate startDate,
                              BigDecimal discountPct, String documentRef) {
        Contract contract = contracts.findWithPriceScheduleById(contractId)
                .orElseThrow(() -> new IllegalArgumentException("Contract not found."));
        promoteDueNextPrice(contract, LocalDate.now());
        PriceTable table = tables.findById(tableId)
                .orElseThrow(() -> new IllegalArgumentException("Choose a valid price table."));
        if (table.getStatus() != PriceStatus.ACTIVE) {
            throw new IllegalArgumentException("Publish the price table before assigning it to a contract.");
        }
        validateScheduleDates(contract, table, startDate);
        if (discountPct == null || discountPct.signum() < 0 || discountPct.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Discount must be between 0 and 100 percent.");
        }
        if (documentRef != null && documentRef.trim().length() > 100) {
            throw new IllegalArgumentException("Document reference is too long (max 100 characters).");
        }
        contract.setNextPriceTable(table);
        contract.setNextStartDate(startDate);
        contract.setNextDiscountPct(discountPct);
        contract.setNextDocumentRef(documentRef == null || documentRef.isBlank() ? null : documentRef.trim());
        contract.setNextConfirmedBy(null);
        contract.setNextConfirmedAt(null);
    }

    @Transactional
    public void confirmNextPrice(Long contractId, String actorEmail) {
        Contract contract = contracts.findWithPriceScheduleById(contractId)
                .orElseThrow(() -> new IllegalArgumentException("Contract not found."));
        if (contract.getNextPriceTable() == null || contract.getNextStartDate() == null
                || contract.getNextDiscountPct() == null) {
            throw new IllegalArgumentException("Save a complete draft price term before confirming it.");
        }
        if (contract.getNextConfirmedAt() != null) {
            throw new IllegalStateException("This price term is already confirmed. Save it again to change it.");
        }
        PriceTable table = contract.getNextPriceTable();
        if (table.getStatus() != PriceStatus.ACTIVE) {
            throw new IllegalArgumentException("Only an ACTIVE price table can be confirmed for a contract.");
        }
        validateScheduleDates(contract, table, contract.getNextStartDate());
        validateCurrentPriceUntilTransition(contract, contract.getNextStartDate());
        UserAccount actor = users.findByEmailIgnoreCase(actorEmail)
                .orElseThrow(() -> new IllegalStateException("Could not identify the signed-in administrator."));
        contract.setNextConfirmedBy(actor);
        contract.setNextConfirmedAt(Instant.now());
    }

    @Transactional(readOnly = true)
    public List<PriceImpact> impacts(Long tableId) {
        LocalDate today = LocalDate.now();
        return contracts.findPriceImpacts(tableId).stream().map(contract -> {
            boolean current = contract.getPriceTable() != null && tableId.equals(contract.getPriceTable().getId());
            boolean next = contract.getNextPriceTable() != null && tableId.equals(contract.getNextPriceTable().getId());
            String nextPrice = contract.getNextPriceTable() == null ? "None"
                    : contract.getNextPriceTable().getCode() + " from " + contract.getNextStartDate();
            String impact;
            if (current && next && contract.getNextConfirmedAt() != null) {
                impact = contract.getNextStartDate().isAfter(today)
                        ? "Orders stop now; next price also expires on " + contract.getNextStartDate()
                        : "New orders stop now";
            } else if (current) {
                impact = contract.getNextConfirmedAt() != null && contract.getNextStartDate().isAfter(today)
                        ? "New orders stop now; next price starts " + contract.getNextStartDate()
                        : "New orders stop now";
            } else if (next && contract.getNextConfirmedAt() != null) {
                impact = "Next price cannot start on " + contract.getNextStartDate();
            } else {
                impact = "Draft price term becomes unusable";
            }
            return new PriceImpact(contract.getContractNo(), contract.getCustomer().getName(), nextPrice, impact);
        }).toList();
    }

    public static PriceTable tableFor(Customer customer, LocalDate day) {
        if (customer.getContract() == null) return null;
        Contract contract = customer.getContract();
        if (!contract.isRunningOn(day)) return null;
        return contract.priceTableOn(day);
    }

    private static void validateScheduleDates(Contract contract, PriceTable table, LocalDate startDate) {
        if (startDate == null) throw new IllegalArgumentException("Start date is required.");
        if (startDate.isBefore(contract.getStartDate())
                || (contract.getEndDate() != null && startDate.isAfter(contract.getEndDate()))) {
            throw new IllegalArgumentException("Price term must start within the contract period.");
        }
        if (startDate.isBefore(table.getEffectiveFrom())
                || (table.getEffectiveTo() != null && startDate.isAfter(table.getEffectiveTo()))) {
            throw new IllegalArgumentException("Price table is not in effect on the price term start date.");
        }
        if (contract.getEndDate() == null && table.getEffectiveTo() != null) {
            throw new IllegalArgumentException("An open-ended contract needs a price table with no end date.");
        }
        if (contract.getEndDate() != null && table.getEffectiveTo() != null
                && table.getEffectiveTo().isBefore(contract.getEndDate())) {
            throw new IllegalArgumentException("Price table expires before the contract ends. Choose a table that covers the full remaining contract period.");
        }
    }

    private static void validateCurrentPriceUntilTransition(Contract contract, LocalDate nextStartDate) {
        if (!nextStartDate.isAfter(contract.getStartDate())) return;
        PriceTable current = contract.getPriceTable();
        if (current == null) {
            throw new IllegalArgumentException("The contract has no current price table for the period before the next price starts.");
        }
        if (current.getStatus() != PriceStatus.ACTIVE) {
            throw new IllegalArgumentException("The current price table is not ACTIVE through the transition.");
        }
        LocalDate currentEnd = nextStartDate.minusDays(1);
        if (current.getEffectiveFrom().isAfter(contract.getStartDate())
                || (current.getEffectiveTo() != null && current.getEffectiveTo().isBefore(currentEnd))) {
            throw new IllegalArgumentException("The current price table expires before the next signed price starts. Choose a continuous transition date or renew the contract.");
        }
    }

    private static void promoteDueNextPrice(Contract contract, LocalDate today) {
        if (contract.getNextConfirmedAt() == null || contract.getNextStartDate() == null
                || contract.getNextStartDate().isAfter(today)) return;
        contract.setPriceTable(contract.getNextPriceTable());
        contract.setDiscountPct(contract.getNextDiscountPct());
        contract.setNextPriceTable(null);
        contract.setNextStartDate(null);
        contract.setNextDiscountPct(null);
        contract.setNextConfirmedBy(null);
        contract.setNextConfirmedAt(null);
        contract.setNextDocumentRef(null);
    }
}
