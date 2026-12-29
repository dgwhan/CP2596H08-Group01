package com.example.logistics.accountant.service;

import com.example.logistics.accountant.exception.StatementDraftException;
import com.example.logistics.accountant.exception.StatementStaleException;
import com.example.logistics.accountant.repository.CodCollectionRepository;
import com.example.logistics.accountant.repository.ReconciliationStatementRepository;
import com.example.logistics.accountant.repository.StatementLineRepository;
import com.example.logistics.accountant.repository.StatementSourceRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.complaint.repository.CompensationRepository;
import com.example.logistics.entities.BankAccount;
import com.example.logistics.entities.OrderFeeLine;
import com.example.logistics.entities.ReconciliationStatement;
import com.example.logistics.entities.StatementLine;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.CodStatus;
import com.example.logistics.entities.enums.FeeLineType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.StatementLineType;
import com.example.logistics.entities.enums.StatementStatus;
import com.example.logistics.accountant.dto.TransferCommand;
import com.example.logistics.sender.service.BankAccountService;
import com.example.logistics.sender.service.ChangeRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Service
@RequiredArgsConstructor
public class StatementCloseService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final List<StatementStatus> CLOSED_STATUSES = List.of(StatementStatus.CLOSED, StatementStatus.PAID);

    private final ReconciliationStatementRepository statements;
    private final StatementLineRepository lines;
    private final CodCollectionRepository codCollections;
    private final StatementSourceRepository sourceOrders;
    private final com.example.logistics.order.repository.OrderFeeLineRepository orderFees;
    private final BankAccountService bankAccounts;
    private final ChangeRequestService changeRequests;
    private final UserAccountRepository users;
    private final AuditService audit;

    @Transactional
    public ReconciliationStatement close(Long statementId, String actorEmail) {
        ReconciliationStatement statement = lockDraft(statementId);
        List<StatementLine> statementLines = lines.findByStatementIdOrderById(statementId);
        Map<Long, List<StatementLine>> byOrder = new HashMap<>();
        statementLines.stream().filter(line -> line.getOrder() != null)
                .forEach(line -> byOrder.computeIfAbsent(line.getOrder().getId(), ignored -> new ArrayList<>()).add(line));

        Instant from = statement.getPeriodFrom().atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant cutoff = statement.getPeriodTo().plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        List<com.example.logistics.entities.CodCollection> eligibleCod = codCollections.findStatementEligibleDelivered(
                statement.getCustomer().getId(), statement.getContract().getId(), from, cutoff,
                CodStatus.REMITTED, OrderStatus.DELIVERED, CLOSED_STATUSES, StatementLineType.COD);
        List<com.example.logistics.entities.ShipmentOrder> eligibleReturns = sourceOrders.findStatementEligibleReturns(
                statement.getCustomer().getId(), statement.getContract().getId(), from, cutoff,
                OrderStatus.RETURNED, FeeSettlement.COD_SETTLED, FeeLineType.RETURN,
                StatementLineType.DELIVERY_FEE, StatementLineType.RETURN_FEE, CLOSED_STATUSES);
        Set<Long> currentSourceIds = new HashSet<>();
        eligibleCod.forEach(collection -> currentSourceIds.add(collection.getOrder().getId()));
        Map<Long, BigDecimal> returnAmounts = returnAmounts(eligibleReturns);
        eligibleReturns.stream().filter(order -> returnAmounts.getOrDefault(order.getId(), BigDecimal.ZERO).signum() != 0)
                .forEach(order -> currentSourceIds.add(order.getId()));
        if (!currentSourceIds.equals(byOrder.keySet())) throw new StatementStaleException();

        Map<Long, com.example.logistics.entities.CodCollection> codByOrder = new HashMap<>();
        eligibleCod.forEach(collection -> codByOrder.put(collection.getOrder().getId(), collection));
        Map<Long, com.example.logistics.entities.ShipmentOrder> returnByOrder = new HashMap<>();
        eligibleReturns.forEach(order -> returnByOrder.put(order.getId(), order));
        for (Long orderId : new TreeSet<>(byOrder.keySet())) {
            var order = sourceOrders.lockOrderById(orderId).orElseThrow(StatementStaleException::new);
            if (order.isHoldFromRecon() || !order.getCustomer().getId().equals(statement.getCustomer().getId())
                    || !order.getContract().getId().equals(statement.getContract().getId())) {
                throw new StatementStaleException();
            }
            List<StatementLine> orderLines = byOrder.get(orderId);
            boolean deliveredCod = orderLines.stream().anyMatch(line -> line.getLineType() == StatementLineType.COD);
            if (deliveredCod) {
                var collection = codCollections.findWithLockByOrderId(orderId).orElseThrow(StatementStaleException::new);
                if (collection.getStatus() != CodStatus.REMITTED || order.getStatus() != OrderStatus.DELIVERED
                        || collection.getCollectedAt().isBefore(from) || !collection.getCollectedAt().isBefore(cutoff)
                        || collection.getCollectedAmount().compareTo(amountFor(orderLines, StatementLineType.COD)) != 0
                        || order.getTotalFee().negate().compareTo(amountFor(orderLines, StatementLineType.DELIVERY_FEE)) != 0) {
                    throw new StatementStaleException();
                }
                collection.setStatus(CodStatus.RECONCILED);
                order.setFeeSettlement(FeeSettlement.COD_SETTLED);
                sourceOrders.save(order);
            } else {
                var returned = returnByOrder.get(orderId);
                if (returned == null || order.getStatus() != OrderStatus.RETURNED
                        || order.getFeeSettlement() == FeeSettlement.COD_SETTLED
                        || order.getTotalFee().negate().compareTo(amountFor(orderLines, StatementLineType.DELIVERY_FEE)) != 0
                        || returnAmounts.getOrDefault(orderId, BigDecimal.ZERO).negate()
                                .compareTo(amountFor(orderLines, StatementLineType.RETURN_FEE)) != 0) {
                    throw new StatementStaleException();
                }
                order.setFeeSettlement(FeeSettlement.COD_SETTLED);
                sourceOrders.save(order);
            }
        }

        Map<StatementLineType, BigDecimal> sums = new EnumMap<>(StatementLineType.class);
        for (StatementLineType type : StatementLineType.values()) sums.put(type, lines.sumByType(statementId, type));
        SettlementCalculator.Totals totals = SettlementCalculator.calculate(sums);
        BigDecimal lineTotal = sums.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (lineTotal.compareTo(totals.netPayable()) != 0) throw new StatementStaleException();
        statement.setTotalCod(totals.totalCod());
        statement.setTotalFee(totals.totalFee());
        statement.setNetPayable(totals.netPayable());
        statement.setClosedAt(Instant.now());
        statement.setTransferRef(null);
        statement.setPaidAt(null);
        statement.setStatus(totals.netPayable().signum() > 0 ? StatementStatus.CLOSED : StatementStatus.PAID);
        UserAccount actor = actor(actorEmail);
        audit.record(actor, "RECONCILIATION_STATEMENT", statementId, "CLOSE", null,
                Map.of("status", statement.getStatus().name(), "netPayable", totals.netPayable()));
        return statement;
    }

    @Transactional
    public ReconciliationStatement recordTransfer(TransferCommand command, String actorEmail) {
        if (command == null || command.statementId() == null) {
            throw new StatementDraftException("Statement is required.");
        }
        ReconciliationStatement statement = statements.findWithLockById(command.statementId())
                .orElseThrow(() -> new StatementDraftException("Statement was not found."));
        if (statement.getStatus() != StatementStatus.CLOSED) {
            throw new StatementDraftException("Only a closed positive statement can be transferred.");
        }
        if (changeRequests.isPayoutOnHold(statement.getCustomer().getId())) {
            throw new StatementDraftException("COD payouts to this sender are on hold until their pending bank or legal change is reviewed.");
        }
        String transferRef = command.transferRef() == null ? "" : command.transferRef().trim();
        if (transferRef.isEmpty() || transferRef.length() > 50) {
            throw new StatementDraftException("Enter a transfer reference of 50 characters or fewer.");
        }
        LocalDate paidDate = command.paidDate();
        if (paidDate == null) throw new StatementDraftException("Enter the transfer date.");
        // trả đúng tài khoản ghi trên bảng kê; chỉ tìm lại khi lúc lập bảng kê khách chưa có tài khoản
        BankAccount bank = statement.getBankAccount();
        if (bank == null) {
            bank = bankAccounts.payoutAccount(statement.getCustomer().getId(), statement.getPeriodFrom())
                    .orElseThrow(() -> new StatementDraftException("The sender has no bank account yet."));
            statement.setBankAccount(bank);
        }
        statement.setPaidAt(paidDate.atStartOfDay(BUSINESS_ZONE).toInstant());
        statement.setTransferRef(transferRef);
        statement.setStatus(StatementStatus.PAID);
        UserAccount actor = actor(actorEmail);
        audit.record(actor, "RECONCILIATION_STATEMENT", statement.getId(), "TRANSFER", null,
                Map.of("transferRef", transferRef, "paidDate", paidDate.toString(),
                        "bankAccountId", bank.getId()));
        return statement;
    }

    private ReconciliationStatement lockDraft(Long statementId) {
        ReconciliationStatement statement = statements.findWithLockById(statementId)
                .orElseThrow(() -> new StatementDraftException("Statement was not found."));
        if (statement.getStatus() != StatementStatus.DRAFT) {
            throw new StatementDraftException("Only draft statements can be closed.");
        }
        return statement;
    }

    private Map<Long, BigDecimal> returnAmounts(List<com.example.logistics.entities.ShipmentOrder> orders) {
        List<Long> ids = orders.stream().map(com.example.logistics.entities.ShipmentOrder::getId).toList();
        if (ids.isEmpty()) return Map.of();
        Map<Long, BigDecimal> totals = new HashMap<>();
        for (OrderFeeLine fee : orderFees.findForOrders(ids, FeeLineType.RETURN)) {
            totals.merge(fee.getOrder().getId(), fee.getAmount(), BigDecimal::add);
        }
        return totals;
    }

    private static BigDecimal amountFor(List<StatementLine> orderLines, StatementLineType type) {
        return orderLines.stream().filter(line -> line.getLineType() == type).map(StatementLine::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private UserAccount actor(String email) {
        return users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new StatementDraftException("Accountant account was not found."));
    }
}
