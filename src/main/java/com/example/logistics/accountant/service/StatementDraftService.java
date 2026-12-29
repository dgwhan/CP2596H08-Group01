package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.AdjustmentCommand;
import com.example.logistics.accountant.dto.StatementListRow;
import com.example.logistics.accountant.exception.StatementDraftException;
import com.example.logistics.accountant.repository.ArCustomerRepository;
import com.example.logistics.accountant.repository.ContractRepository;
import com.example.logistics.accountant.repository.CodCollectionRepository;
import com.example.logistics.accountant.repository.ReconciliationStatementRepository;
import com.example.logistics.accountant.repository.StatementLineRepository;
import com.example.logistics.accountant.repository.StatementSourceRepository;
import com.example.logistics.complaint.repository.CompensationRepository;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Compensation;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.OrderFeeLine;
import com.example.logistics.entities.ReconciliationStatement;
import com.example.logistics.entities.StatementLine;
import com.example.logistics.entities.enums.BillingCycle;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.CompensationStatus;
import com.example.logistics.entities.enums.CodStatus;
import com.example.logistics.entities.enums.FeeLineType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.StatementLineType;
import com.example.logistics.entities.enums.StatementStatus;
import com.example.logistics.sender.service.BankAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StatementDraftService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final List<StatementStatus> CLOSED_STATUSES = List.of(StatementStatus.CLOSED, StatementStatus.PAID);

    private final ReconciliationStatementRepository statements;
    private final StatementLineRepository lines;
    private final CodCollectionRepository codCollections;
    private final StatementSourceRepository sourceOrders;
    private final OrderFeeLineRepository orderFees;
    private final ContractRepository contracts;
    private final ArCustomerRepository customers;
    private final CompensationRepository compensations;
    private final BankAccountService bankAccounts;

    public record SuggestedPeriod(Contract contract, LocalDate periodFrom, LocalDate periodTo) {
        public boolean endedBefore(LocalDate today) { return periodTo.isBefore(today); }
    }

    public record ContractChoice(Long id, String contractNo) { }
    public record SenderChoice(Long id, String code, String name) { }

    private record ValidatedDraftRequest(Customer customer, Contract contract, YearMonth periodMonth) { }

    @Transactional(readOnly = true)
    public List<SenderChoice> searchSenders(String keyword) {
        String query = keyword == null ? "" : keyword.trim().toLowerCase(java.util.Locale.ROOT);
        return contracts.findSenderCustomersWithActiveContract(ContractStatus.ACTIVE, query, PageRequest.of(0, 20))
                .stream().map(customer -> new SenderChoice(customer.getId(), customer.getCode(), customer.getName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ContractChoice> searchContracts(Long customerId, String keyword) {
        if (customerId == null) {
            return List.of();
        }
        String query = keyword == null ? "" : keyword.trim().toLowerCase(java.util.Locale.ROOT);
        return contracts.findByCustomerIdAndStatusOrderByContractNo(customerId, ContractStatus.ACTIVE).stream()
                .filter(contract -> query.isEmpty()
                        || contract.getContractNo().toLowerCase(java.util.Locale.ROOT).contains(query))
                .limit(20)
                .map(contract -> new ContractChoice(contract.getId(), contract.getContractNo()))
                .toList();
    }

    @Transactional(readOnly = true)
    public SuggestedPeriod suggest(Long customerId, Long contractId) {
        return suggest(validateDraftRequest(customerId, contractId, null, false).contract(), null);
    }

    private SuggestedPeriod suggest(Contract contract, YearMonth selectedMonth) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if (selectedMonth != null && contract.getReconCycle() != BillingCycle.MONTHLY) {
            throw new StatementDraftException("Select a month only for a monthly contract.");
        }
        LocalDate periodTo = selectedMonth == null
                ? latestCompletedPeriodEnd(today, contract.getReconCycle())
                : selectedMonth.atEndOfMonth();
        if (!periodTo.isBefore(today)) {
            throw new StatementDraftException("Select a month whose reconciliation cycle has ended.");
        }
        if (contract.getEndDate() != null && contract.getEndDate().isBefore(periodTo)) {
            if (selectedMonth != null && contract.getEndDate().isBefore(selectedMonth.atDay(1))) {
                throw new StatementDraftException("The selected month is outside the contract period.");
            }
            periodTo = contract.getEndDate();
        }
        if (!periodTo.isBefore(today) || contract.getStartDate().isAfter(periodTo)) {
            throw new StatementDraftException("No completed reconciliation cycle is available for this contract.");
        }
        List<ReconciliationStatement> latestClosed = statements.findLatestForContract(
                contract.getId(), CLOSED_STATUSES, PageRequest.of(0, 1));
        if (!latestClosed.isEmpty() && !latestClosed.getFirst().getPeriodTo().isBefore(periodTo)) {
            throw new StatementDraftException("There is no newer completed cycle available for this contract.");
        }
        LocalDate cycleStart = switch (contract.getReconCycle()) {
            case WEEKLY -> periodTo.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
            case MONTHLY -> periodTo.withDayOfMonth(1);
        };
        LocalDate periodFrom = contract.getStartDate().isAfter(cycleStart) ? contract.getStartDate() : cycleStart;
        return new SuggestedPeriod(contract, periodFrom, periodTo);
    }

    @Transactional
    public ReconciliationStatement create(Long customerId, Long contractId) {
        return createInternal(customerId, contractId, null, false);
    }

    @Transactional
    public ReconciliationStatement create(Long customerId, Long contractId, String periodMonth) {
        return createInternal(customerId, contractId, periodMonth, true);
    }

    private ReconciliationStatement createInternal(Long customerId, Long contractId, String periodMonth,
                                                    boolean requireSelectedMonth) {
        ValidatedDraftRequest request = validateDraftRequest(customerId, contractId, periodMonth, requireSelectedMonth);
        Customer customer = customers.lockById(request.customer().getId())
                .orElseThrow(() -> new StatementDraftException("Sender was not found."));
        if (statements.existsByCustomerIdAndStatus(customer.getId(), StatementStatus.DRAFT)) {
            throw new StatementDraftException("This sender already has a draft reconciliation statement.");
        }
        SuggestedPeriod suggested = suggest(request.contract(), request.periodMonth());
        if (!suggested.endedBefore(LocalDate.now(BUSINESS_ZONE))) {
            throw new StatementDraftException("A draft can only be created after its period has ended.");
        }
        if (statements.countOverlapping(customer.getId(), suggested.periodFrom(), suggested.periodTo()) > 0) {
            throw new StatementDraftException("This period overlaps an existing statement for the sender.");
        }
        Contract contract = suggested.contract();
        ReconciliationStatement statement = new ReconciliationStatement();
        statement.setCustomer(customer);
        statement.setContract(contract);
        statement.setBankAccount(bankAccounts.payoutAccount(customer.getId(), suggested.periodFrom()).orElse(null));
        statement.setPeriodFrom(suggested.periodFrom());
        statement.setPeriodTo(suggested.periodTo());
        statement.setTotalCod(BigDecimal.ZERO);
        statement.setTotalFee(BigDecimal.ZERO);
        statement.setNetPayable(BigDecimal.ZERO);
        statement.setStatus(StatementStatus.DRAFT);
        statement = statements.save(statement);
        rebuildLocked(statement);
        return statement;
    }

    private ValidatedDraftRequest validateDraftRequest(Long customerId, Long contractId, String periodMonth,
                                                       boolean requireSelectedMonth) {
        if (customerId == null) {
            throw new StatementDraftException("Select a sender.");
        }
        if (contractId == null) {
            throw new StatementDraftException("Select a contract.");
        }
        Customer customer = customers.findById(customerId)
                .orElseThrow(() -> new StatementDraftException("Sender was not found."));
        Contract contract = contracts.findWithCustomerById(contractId)
                .orElseThrow(() -> new StatementDraftException("Contract was not found."));
        if (!Objects.equals(contract.getCustomer().getId(), customerId)) {
            throw new StatementDraftException("The selected contract does not belong to this sender.");
        }
        if (contract.getStatus() != ContractStatus.ACTIVE) {
            throw new StatementDraftException("Select an active contract.");
        }
        YearMonth selectedMonth = null;
        if (periodMonth != null && !periodMonth.isBlank()) {
            try {
                selectedMonth = YearMonth.parse(periodMonth);
            } catch (DateTimeParseException ex) {
                throw new StatementDraftException("Choose a valid month.");
            }
        }
        if (requireSelectedMonth && contract.getReconCycle() == BillingCycle.MONTHLY && selectedMonth == null) {
            throw new StatementDraftException("Choose the month for the missing draft.");
        }
        return new ValidatedDraftRequest(customer, contract, selectedMonth);
    }

    @Transactional
    public ReconciliationStatement rebuildLines(Long statementId) {
        ReconciliationStatement statement = requireDraft(statementId);
        rebuildLocked(statement);
        return statement;
    }

    @Transactional
    public void hold(Long statementId, Long orderId, String reason) {
        ReconciliationStatement statement = requireDraft(statementId);
        String holdReason = reason == null ? "" : reason.trim();
        if (holdReason.isEmpty()) throw new StatementDraftException("Enter a reason for holding this order.");
        if (holdReason.length() > 255) throw new StatementDraftException("Hold reason must be 255 characters or fewer.");
        if (orderId == null || !lines.existsForStatementAndOrder(statementId, orderId)) {
            throw new StatementDraftException("The order is not part of this draft.");
        }
        var order = sourceOrders.findById(orderId)
                .orElseThrow(() -> new StatementDraftException("Order was not found."));
        order.setHoldFromRecon(true);
        order.setHoldReason(holdReason);
        sourceOrders.save(order);
        lines.deleteForStatementAndOrder(statementId, orderId);
        refreshTotals(statement);
    }

    @Transactional
    public void release(Long statementId, Long orderId) {
        ReconciliationStatement statement = requireDraft(statementId);
        var order = sourceOrders.findById(orderId)
                .orElseThrow(() -> new StatementDraftException("Order was not found."));
        Instant from = statement.getPeriodFrom().atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant cutoff = statement.getPeriodTo().plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        if (!sourceOrders.belongsToStatementPeriod(orderId, statement.getCustomer().getId(),
                statement.getContract().getId(), from, cutoff, OrderStatus.RETURNED)) {
            throw new StatementDraftException("The order does not belong to this statement period.");
        }
        if (!order.isHoldFromRecon()) throw new StatementDraftException("This order is not on hold.");
        order.setHoldFromRecon(false);
        order.setHoldReason(null);
        sourceOrders.save(order);
    }

    @Transactional
    public void addAdjustment(AdjustmentCommand command) {
        if (command == null || command.statementId() == null) {
            throw new StatementDraftException("Statement is required.");
        }
        ReconciliationStatement statement = requireDraft(command.statementId());
        if (command.amount() == null || command.amount().signum() == 0) {
            throw new StatementDraftException("Adjustment amount must be non-zero.");
        }
        String note = command.note() == null ? "" : command.note().trim();
        if (note.isEmpty()) throw new StatementDraftException("Enter a note for this adjustment.");
        if (note.length() > 255) throw new StatementDraftException("Adjustment note must be 255 characters or fewer.");

        if (command.compensationId() != null) {
            Compensation compensation = compensations.lockById(command.compensationId())
                    .orElseThrow(() -> new StatementDraftException("Compensation was not found."));
            if (compensation.getStatement() != null || compensation.getInvoice() != null
                    || compensation.getStatus() != CompensationStatus.APPROVED) {
                throw new StatementDraftException("This compensation has already been booked.");
            }
            if (!Objects.equals(compensation.getComplaint().getOrder().getCustomer().getId(),
                    statement.getCustomer().getId())) {
                throw new StatementDraftException("Compensation belongs to another sender.");
            }
            if (command.amount().compareTo(compensation.getAmount()) != 0) {
                throw new StatementDraftException("Adjustment amount must match the approved compensation.");
            }
            compensation.setStatement(statement);
            compensation.setStatus(CompensationStatus.ISSUED);
            compensations.save(compensation);
        }

        StatementLine line = line(statement, null, null, StatementLineType.ADJUSTMENT, command.amount(), note);
        lines.save(line);
        refreshTotals(statement);
    }

    @Transactional
    public void cancelDraft(Long statementId) {
        ReconciliationStatement statement = requireDraft(statementId);
        List<Compensation> linkedCompensations = compensations.findByStatementId(statementId);
        linkedCompensations.forEach(compensation -> {
            compensation.setStatement(null);
            compensation.setStatus(CompensationStatus.APPROVED);
        });
        compensations.saveAll(linkedCompensations);
        lines.deleteForStatement(statementId);
        statements.delete(statement);
    }

    @Transactional(readOnly = true)
    public List<com.example.logistics.entities.ShipmentOrder> heldOrders(Long statementId) {
        ReconciliationStatement statement = statements.findDetailsById(statementId)
                .orElseThrow(() -> new StatementDraftException("Statement was not found."));
        Instant from = statement.getPeriodFrom().atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant cutoff = statement.getPeriodTo().plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        return sourceOrders.findHeldForStatementPeriod(statement.getCustomer().getId(), statement.getContract().getId(),
                from, cutoff, OrderStatus.RETURNED);
    }

    @Transactional(readOnly = true)
    public List<Compensation> availableCompensations(Long statementId) {
        ReconciliationStatement statement = statements.findDetailsById(statementId)
                .orElseThrow(() -> new StatementDraftException("Statement was not found."));
        return compensations.findAvailableForStatement(statement.getCustomer().getId(), CompensationStatus.APPROVED);
    }

    private ReconciliationStatement requireDraft(Long statementId) {
        ReconciliationStatement statement = statements.findWithLockById(statementId)
                .orElseThrow(() -> new StatementDraftException("Statement was not found."));
        if (statement.getStatus() != StatementStatus.DRAFT) {
            throw new StatementDraftException("This action is only available for draft statements.");
        }
        return statement;
    }

    private void refreshTotals(ReconciliationStatement statement) {
        Map<StatementLineType, BigDecimal> sums = new EnumMap<>(StatementLineType.class);
        for (StatementLineType type : StatementLineType.values()) {
            sums.put(type, lines.sumByType(statement.getId(), type));
        }
        SettlementCalculator.Totals totals = SettlementCalculator.calculate(sums);
        statement.setTotalCod(totals.totalCod());
        statement.setTotalFee(totals.totalFee());
        statement.setNetPayable(totals.netPayable());
    }

    private void rebuildLocked(ReconciliationStatement statement) {
        Long statementId = statement.getId();
        lines.deleteRebuildable(statementId, StatementLineType.ADJUSTMENT);
        Instant from = statement.getPeriodFrom().atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant cutoff = statement.getPeriodTo().plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        List<StatementLine> generated = new ArrayList<>();

        var delivered = codCollections.findStatementEligibleDelivered(statement.getCustomer().getId(),
                statement.getContract().getId(), from, cutoff, CodStatus.REMITTED, OrderStatus.DELIVERED,
                CLOSED_STATUSES, StatementLineType.COD);
        for (var collection : delivered) {
            generated.add(line(statement, collection.getOrder(), collection, StatementLineType.COD,
                    collection.getCollectedAmount(), "Remitted COD"));
            generated.add(line(statement, collection.getOrder(), collection, StatementLineType.DELIVERY_FEE,
                    collection.getOrder().getTotalFee().negate(), "Delivery fee"));
        }

        var returned = sourceOrders.findStatementEligibleReturns(statement.getCustomer().getId(),
                statement.getContract().getId(), from, cutoff, OrderStatus.RETURNED, FeeSettlement.COD_SETTLED,
                FeeLineType.RETURN, StatementLineType.DELIVERY_FEE, StatementLineType.RETURN_FEE, CLOSED_STATUSES);
        List<Long> returnOrderIds = returned.stream().map(o -> o.getId()).toList();
        Map<Long, BigDecimal> returnTotals = returnOrderIds.isEmpty() ? Map.of()
                : orderFees.findForOrders(returnOrderIds, FeeLineType.RETURN).stream().collect(Collectors.groupingBy(
                        f -> f.getOrder().getId(), Collectors.reducing(BigDecimal.ZERO, OrderFeeLine::getAmount, BigDecimal::add)));
        for (var order : returned) {
            BigDecimal returnFee = returnTotals.get(order.getId());
            if (returnFee == null || returnFee.signum() == 0) continue;
            generated.add(line(statement, order, null, StatementLineType.DELIVERY_FEE,
                    order.getTotalFee().negate(), "Return delivery fee"));
            generated.add(line(statement, order, null, StatementLineType.RETURN_FEE,
                    returnFee.negate(), "Return fee"));
        }

        List<ReconciliationStatement> previous = statements.findPreviousClosed(statement.getCustomer().getId(),
                CLOSED_STATUSES, statement.getPeriodFrom(), PageRequest.of(0, 1));
        if (!previous.isEmpty() && previous.getFirst().getNetPayable().signum() < 0) {
            var prior = previous.getFirst();
            generated.add(line(statement, null, null, StatementLineType.CARRY_OVER, prior.getNetPayable(),
                    String.format("Carry-over from statement %s", StatementListRow.no(prior.getId()))));
        }
        lines.saveAll(generated);
        Map<StatementLineType, BigDecimal> sums = new EnumMap<>(StatementLineType.class);
        for (StatementLineType type : StatementLineType.values()) sums.put(type, lines.sumByType(statementId, type));
        SettlementCalculator.Totals totals = SettlementCalculator.calculate(sums);
        statement.setTotalCod(totals.totalCod());
        statement.setTotalFee(totals.totalFee());
        statement.setNetPayable(totals.netPayable());
        BigDecimal allLines = sums.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (allLines.compareTo(totals.netPayable()) != 0) {
            throw new IllegalStateException("Settlement total does not match the sum of statement lines.");
        }
    }

    private static StatementLine line(ReconciliationStatement statement,
                                      com.example.logistics.entities.ShipmentOrder order,
                                      com.example.logistics.entities.CodCollection collection,
                                      StatementLineType type, BigDecimal amount, String note) {
        StatementLine line = new StatementLine();
        line.setStatement(statement);
        line.setOrder(order);
        line.setCodCollection(collection);
        line.setLineType(type);
        line.setAmount(amount == null ? BigDecimal.ZERO : amount);
        line.setNote(note);
        return line;
    }

    private static LocalDate latestCompletedPeriodEnd(LocalDate today, BillingCycle cycle) {
        return switch (cycle) {
            case WEEKLY -> today.minusDays(1)
                    .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.SUNDAY));
            case MONTHLY -> today.withDayOfMonth(1).minusDays(1);
        };
    }
}
