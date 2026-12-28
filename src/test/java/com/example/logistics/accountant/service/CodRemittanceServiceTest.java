package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.CodPendingItem;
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
import com.example.logistics.entities.CodCollection;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.enums.CodStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CodRemittanceServiceTest {
    @Mock private CodCollectionRepository codCollections;
    @Mock private StaffPayrollRepository staff;
    @Mock private CodRemittanceRepository remittances;
    @Mock private StaffCodDebtRepository debts;
    @Mock private UserAccountRepository users;
    @Mock private AuditService audit;
    @InjectMocks private CodRemittanceService service;

    @Test
    void findStaffHoldingCodTrimsKeywordAndUsesNonNullCutoff() {
        Instant before = Instant.parse("2026-12-28T00:00:00Z");
        PageRequest pageable = PageRequest.of(1, 20);

        service.findStaffHoldingCod("  NV-012  ", before, "oldest", pageable);

        verify(codCollections).findStaffHoldingCod("NV-012", before, "oldest", CodStatus.PENDING, pageable);
    }

    @Test
    void detailSummaryAndTotalAreIndependentOfTheVisiblePage() {
        LocalDate throughDate = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        Instant before = throughDate.plusDays(1).atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
        StaffProfile profile = new StaffProfile();
        profile.setId(12L);
        profile.setEmployeeCode("NV-012");
        profile.setFullName("Nguyễn Văn A");
        ShipmentOrder order = new ShipmentOrder();
        order.setWaybillNo("KG-0001");
        CodCollection collection = new CodCollection();
        collection.setId(1L);
        collection.setOrder(order);
        collection.setCollectedAt(throughDate.minusDays(1).atTime(9, 0)
                .atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant());
        collection.setCollectedAmount(new BigDecimal("100000"));
        PageRequest pageable = PageRequest.of(2, 20);

        when(staff.findById(12L)).thenReturn(Optional.of(profile));
        when(codCollections.findPendingByStaffAndWaybill(12L, CodStatus.PENDING, "KG-0001", before, pageable))
                .thenReturn(new PageImpl<>(List.of(collection), pageable, 41));
        when(codCollections.countPendingThrough(12L, CodStatus.PENDING, before)).thenReturn(45L);
        when(codCollections.sumPending(12L, CodStatus.PENDING, before)).thenReturn(new BigDecimal("8500000"));

        var detail = service.findPending(12L, " KG-0001 ", throughDate, pageable);
        BigDecimal total = service.sumPending(12L, throughDate);

        assertEquals(45L, detail.pendingCount());
        assertEquals(41L, detail.orders().getTotalElements());
        assertEquals("KG-0001", detail.orders().getContent().getFirst().waybillNo());
        assertTrue(detail.orders().getContent().getFirst().overdue());
        assertEquals(new BigDecimal("8500000"), total);
        verify(codCollections).countPendingThrough(12L, CodStatus.PENDING, before);
        verify(codCollections).sumPending(12L, CodStatus.PENDING, before);
    }

    @Test
    void fullPaymentRemitsEveryLockedOrderWithoutCreatingDebt() {
        var rows = pendingRows("300.00", "200.00");
        when(codCollections.findWithLockByStaffIdAndStatusAndCollectedAtBefore(any(), any(), any())).thenReturn(rows);
        when(users.findByEmailIgnoreCase("acct@example.com")).thenReturn(Optional.of(new UserAccount()));
        when(remittances.nextId()).thenReturn(901L);
        when(remittances.save(any(CodRemittance.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CodRemittance result = service.create(new RemittanceCommand(12L, new BigDecimal("500"),
                new BigDecimal("500.00"), LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))), "acct@example.com");

        assertEquals("COD-" + LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE) + "-901", result.getRemittanceNo());
        assertEquals(0, BigDecimal.ZERO.compareTo(result.getDiffAmount()));
        assertTrue(rows.stream().allMatch(c -> c.getStatus() == CodStatus.REMITTED && c.getRemittance() == result));
        verify(debts, never()).save(any());
        verify(audit).record(any(), org.mockito.ArgumentMatchers.eq("COD_REMITTANCE"), any(),
                org.mockito.ArgumentMatchers.eq("CREATE"), org.mockito.ArgumentMatchers.isNull(), any());
    }

    @Test
    void shortPaymentCreatesDebtForTheExactDifference() {
        var rows = pendingRows("300", "200");
        when(codCollections.findWithLockByStaffIdAndStatusAndCollectedAtBefore(any(), any(), any())).thenReturn(rows);
        when(users.findByEmailIgnoreCase("acct@example.com")).thenReturn(Optional.of(new UserAccount()));
        when(remittances.nextId()).thenReturn(902L);
        when(remittances.save(any(CodRemittance.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.create(new RemittanceCommand(12L, new BigDecimal("450"), new BigDecimal("500"),
                LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))), "acct@example.com");

        assertEquals(new BigDecimal("50"), result.getDiffAmount());
        var debt = org.mockito.ArgumentCaptor.forClass(com.example.logistics.entities.StaffCodDebt.class);
        verify(debts).save(debt.capture());
        assertEquals(new BigDecimal("50"), debt.getValue().getAmount());
        assertEquals(new BigDecimal("50"), debt.getValue().getRemaining());
        assertEquals(com.example.logistics.entities.enums.DebtStatus.PENDING_CONFIRM, debt.getValue().getStatus());
        assertTrue(rows.stream().allMatch(c -> c.getStatus() == CodStatus.REMITTED));
    }

    @Test
    void rejectsOverpaymentAndNegativePayment() {
        var rows = pendingRows("500");
        when(codCollections.findWithLockByStaffIdAndStatusAndCollectedAtBefore(any(), any(), any())).thenReturn(rows);
        var date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        assertThrows(InvalidAmountException.class, () -> service.create(
                new RemittanceCommand(12L, new BigDecimal("501"), new BigDecimal("500"), date), "acct@example.com"));
        assertThrows(InvalidAmountException.class, () -> service.create(
                new RemittanceCommand(12L, new BigDecimal("-1"), new BigDecimal("500"), date), "acct@example.com"));
        verify(remittances, never()).save(any());
    }

    @Test
    void rejectsDuplicateSubmissionAndChangedExpectedTotal() {
        var date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        when(codCollections.findWithLockByStaffIdAndStatusAndCollectedAtBefore(any(), any(), any())).thenReturn(List.of());
        assertThrows(NoPendingCodException.class, () -> service.create(
                new RemittanceCommand(12L, BigDecimal.ZERO, BigDecimal.ZERO, date), "acct@example.com"));
        when(codCollections.findWithLockByStaffIdAndStatusAndCollectedAtBefore(any(), any(), any())).thenReturn(pendingRows("500"));
        assertThrows(CodChangedException.class, () -> service.create(
                new RemittanceCommand(12L, new BigDecimal("500"), new BigDecimal("499"), date), "acct@example.com"));
        verify(remittances, never()).save(any());
    }

    private static List<CodCollection> pendingRows(String... amounts) {
        StaffProfile profile = new StaffProfile(); profile.setId(12L); profile.setEmployeeCode("NV-012");
        return java.util.Arrays.stream(amounts).map(amount -> {
            CodCollection c = new CodCollection(); c.setStaff(profile); c.setCollectedAmount(new BigDecimal(amount)); c.setStatus(CodStatus.PENDING); return c;
        }).toList();
    }
}
