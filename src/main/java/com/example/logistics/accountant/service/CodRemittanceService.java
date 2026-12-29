package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.CodPendingItem;
import com.example.logistics.accountant.dto.CodStaffDetailPage;
import com.example.logistics.accountant.dto.StaffCodSummary;
import com.example.logistics.accountant.dto.RemittanceCommand;
import com.example.logistics.accountant.exception.CodChangedException;
import com.example.logistics.accountant.exception.InvalidAmountException;
import com.example.logistics.accountant.exception.NoPendingCodException;
import com.example.logistics.accountant.repository.CodCollectionRepository;
import com.example.logistics.accountant.repository.CodRemittanceRepository;
import com.example.logistics.accountant.repository.StaffCodDebtRepository;
import com.example.logistics.accountant.repository.StaffPayrollRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.CodRemittance;
import com.example.logistics.entities.StaffCodDebt;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.CodStatus;
import com.example.logistics.entities.enums.DebtStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.time.Instant;
import java.time.format.DateTimeFormatter;

/** Read-only COD views used by the accountant's staff pages. */
@Service
@RequiredArgsConstructor
public class CodRemittanceService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final CodCollectionRepository codCollections;
    private final StaffPayrollRepository staff;
    private final CodRemittanceRepository remittances;
    private final StaffCodDebtRepository debts;
    private final UserAccountRepository users;
    private final AuditService audit;

    /** Finds staff with pending COD before the non-null cutoff. */
    @Transactional(readOnly = true)
    public Page<StaffCodSummary> findStaffHoldingCod(String keyword, Instant before, String sort, Pageable pageable) {
        String query = keyword == null ? "" : keyword.trim();
        return codCollections.findStaffHoldingCod(query, Objects.requireNonNull(before, "before is required"),
                sort == null ? "oldest" : sort, CodStatus.PENDING, pageable);
    }

    /** Loads pending COD through the selected date and the unfiltered count for that date. */
    @Transactional(readOnly = true)
    public CodStaffDetailPage findPending(Long staffId, String waybillNo, LocalDate throughDate, Pageable pageable) {
        var profile = staff.findById(staffId).orElseThrow(() -> new IllegalArgumentException("Staff not found."));
        Instant before = cutoff(throughDate);
        String query = waybillNo == null ? "" : waybillNo.trim();
        Page<CodPendingItem> orders = codCollections
                .findPendingByStaffAndWaybill(staffId, CodStatus.PENDING, query, before, pageable)
                .map(CodPendingItem::from);
        return new CodStaffDetailPage(profile, orders,
                codCollections.countPendingThrough(staffId, CodStatus.PENDING, before));
    }

    /** Returns the pending amount through the selected date, independent of pagination and waybill search. */
    @Transactional(readOnly = true)
    public BigDecimal sumPending(Long staffId, LocalDate throughDate) {
        return codCollections.sumPending(staffId, CodStatus.PENDING, cutoff(throughDate));
    }

    /** Returns the count of overdue pending COD rows through the selected date. */
    @Transactional(readOnly = true)
    public long countOverdue(Long staffId, LocalDate throughDate) {
        Instant overdueCutoff = LocalDate.now(BUSINESS_ZONE).atStartOfDay(BUSINESS_ZONE).toInstant();
        return codCollections.countOverdueThrough(staffId, CodStatus.PENDING, cutoff(throughDate), overdueCutoff);
    }

    /** Creates a remittance atomically for all pending COD through the selected business date. */
    @Transactional
    public CodRemittance create(RemittanceCommand cmd) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new IllegalArgumentException("An authenticated accountant is required.");
        }
        return create(cmd, authentication.getName());
    }

    /** Creates a remittance for the authenticated accountant supplied by the web layer. */
    @Transactional
    public CodRemittance create(RemittanceCommand cmd, String accountantEmail) {
        Objects.requireNonNull(cmd, "command is required");
        Instant before = cutoff(cmd.businessDate());
        var pending = codCollections.findWithLockByStaffIdAndStatusAndCollectedAtBefore(
                cmd.staffId(), CodStatus.PENDING, before);
        if (pending.isEmpty()) throw new NoPendingCodException();

        BigDecimal expected = pending.stream().map(c -> c.getCollectedAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (cmd.expectedShown() == null || expected.compareTo(cmd.expectedShown()) != 0) {
            throw new CodChangedException();
        }
        BigDecimal received = cmd.receivedTotal();
        if (received == null || received.signum() < 0 || received.compareTo(expected) > 0) {
            throw new InvalidAmountException();
        }

        UserAccount actor = users.findByEmailIgnoreCase(accountantEmail)
                .orElseThrow(() -> new IllegalArgumentException("Accountant account not found."));
        var profile = pending.getFirst().getStaff();
        CodRemittance remittance = new CodRemittance();
        remittance.setStaff(profile);
        remittance.setReceivedBy(actor);
        remittance.setBusinessDate(cmd.businessDate());
        remittance.setExpectedTotal(expected);
        remittance.setReceivedTotal(received);
        BigDecimal diff = expected.subtract(received);
        remittance.setDiffAmount(diff);
        remittance.setReceivedAt(Instant.now());
        remittance.setId(remittances.nextId());
        remittance.setRemittanceNo("COD-" + cmd.businessDate().format(DateTimeFormatter.BASIC_ISO_DATE)
                + "-" + remittance.getId());
        remittance = remittances.save(remittance);

        for (var collection : pending) {
            collection.setRemittance(remittance);
            collection.setStatus(CodStatus.REMITTED);
        }
        codCollections.saveAll(pending);
        if (diff.signum() > 0) {
            StaffCodDebt debt = new StaffCodDebt();
            debt.setStaff(profile);
            debt.setRemittance(remittance);
            debt.setAmount(diff);
            debt.setRemaining(diff);
            debt.setStatus(DebtStatus.PENDING_CONFIRM);
            debt.setCreatedAt(remittance.getReceivedAt());
            debts.save(debt);
        }
        audit.record(actor, "COD_REMITTANCE", remittance.getId(), "CREATE", null,
                java.util.Map.of("remittanceNo", remittance.getRemittanceNo(), "staffId", profile.getId(),
                        "expectedTotal", expected, "receivedTotal", received, "diffAmount", diff,
                        "businessDate", cmd.businessDate()));
        return remittance;
    }

    private static Instant cutoff(LocalDate throughDate) {
        Objects.requireNonNull(throughDate, "throughDate is required");
        if (throughDate.isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw new IllegalArgumentException("The remittance date cannot be in the future.");
        }
        return throughDate.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
    }
}
