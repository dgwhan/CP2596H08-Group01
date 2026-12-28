package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.ConfirmDebtCommand;
import com.example.logistics.accountant.dto.DebtPaymentCommand;
import com.example.logistics.accountant.exception.CodDebtException;
import com.example.logistics.accountant.repository.StaffCodDebtPaymentRepository;
import com.example.logistics.accountant.repository.StaffCodDebtRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.StaffCodDebt;
import com.example.logistics.entities.StaffCodDebtPayment;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.DebtStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CodDebtService {
    private final StaffCodDebtRepository debts;
    private final StaffCodDebtPaymentRepository payments;
    private final UserAccountRepository users;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public Page<StaffCodDebt> search(String keyword, String status, Pageable pageable) {
        return debts.search(keyword == null ? "" : keyword.trim(), status == null ? "" : status.trim(), pageable);
    }

    @Transactional(readOnly = true)
    public StaffCodDebt get(Long id) {
        return debts.findDetailsById(id).orElseThrow(() -> new CodDebtException("COD debt was not found."));
    }

    @Transactional(readOnly = true)
    public java.util.List<StaffCodDebtPayment> payments(Long debtId) {
        return payments.findByDebtIdOrderByPaidAtDescIdDesc(debtId);
    }

    @Transactional
    public StaffCodDebt confirm(ConfirmDebtCommand command) {
        return confirm(command, currentAccountant());
    }

    @Transactional
    public StaffCodDebt confirm(ConfirmDebtCommand command, String accountantEmail) {
        Objects.requireNonNull(command, "command is required");
        if (command.decisionNo() == null || command.decisionNo().isBlank() || command.decisionDate() == null) {
            throw new CodDebtException("Decision number and decision date are required.");
        }
        if (command.decisionNo().trim().length() > 50) throw new CodDebtException("Decision number must be 50 characters or fewer.");
        StaffCodDebt debt = debts.findWithLockById(command.debtId())
                .orElseThrow(() -> new CodDebtException("COD debt was not found."));
        if (debt.getStatus() != DebtStatus.PENDING_CONFIRM) {
            throw new CodDebtException("Only pending confirmation debts can be confirmed.");
        }
        UserAccount actor = actor(accountantEmail);
        Map<String, Object> before = Map.of("status", debt.getStatus(), "decisionNo", debt.getDecisionNo() == null ? "" : debt.getDecisionNo());
        debt.setDecisionNo(command.decisionNo().trim());
        debt.setDecisionDate(command.decisionDate());
        debt.setStatus(DebtStatus.CONFIRMED);
        audit.record(actor, "STAFF_COD_DEBT", debt.getId(), "CONFIRM", before,
                Map.of("status", debt.getStatus(), "decisionNo", debt.getDecisionNo(), "decisionDate", debt.getDecisionDate()));
        return debt;
    }

    @Transactional
    public StaffCodDebtPayment recordPayment(DebtPaymentCommand command) {
        return recordPayment(command, currentAccountant());
    }

    @Transactional
    public StaffCodDebtPayment recordPayment(DebtPaymentCommand command, String accountantEmail) {
        Objects.requireNonNull(command, "command is required");
        StaffCodDebt debt = debts.findWithLockById(command.debtId())
                .orElseThrow(() -> new CodDebtException("COD debt was not found."));
        if (debt.getStatus() == DebtStatus.SETTLED) throw new CodDebtException("This COD debt is already settled.");
        if (command.amount() == null || command.amount().signum() <= 0
                || command.amount().compareTo(debt.getRemaining()) > 0) {
            throw new CodDebtException("Payment must be greater than zero and no more than the remaining debt.");
        }
        UserAccount actor = actor(accountantEmail);
        StaffCodDebtPayment payment = new StaffCodDebtPayment();
        payment.setDebt(debt);
        payment.setAmount(command.amount());
        payment.setPaidAt(Instant.now());
        payment.setReceivedBy(actor);
        payment.setNote(command.note() == null || command.note().isBlank() ? null : command.note().trim());
        payments.save(payment);
        debt.setRemaining(debt.getRemaining().subtract(command.amount()));
        if (debt.getRemaining().signum() == 0) debt.setStatus(DebtStatus.SETTLED);
        audit.record(actor, "STAFF_COD_DEBT", debt.getId(), "PAYMENT", null,
                Map.of("paymentAmount", command.amount(), "remaining", debt.getRemaining(), "status", debt.getStatus()));
        return payment;
    }

    private UserAccount actor(String email) {
        return users.findByEmailIgnoreCase(email).orElseThrow(() -> new CodDebtException("Accountant account was not found."));
    }

    private static String currentAccountant() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new CodDebtException("An authenticated accountant is required.");
        }
        return authentication.getName();
    }
}
