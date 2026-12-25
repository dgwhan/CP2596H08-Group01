package com.example.logistics.accountant;

import com.example.logistics.accountant.dto.ArInvoiceListItem;
import com.example.logistics.accountant.dto.ArReceivablesListView;
import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.accountant.service.ArInvoiceService;
import com.example.logistics.accountant.service.CompensationService;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.complaint.repository.CompensationRepository;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class CompensationServiceTest {
    private final CompensationRepository compensations = mock(CompensationRepository.class);
    private final ArInvoiceRepository invoices = mock(ArInvoiceRepository.class);
    private final ArAdjustmentNoteRepository adjustments = mock(ArAdjustmentNoteRepository.class);
    private final ArInvoiceService receivables = mock(ArInvoiceService.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final CompensationService service = new CompensationService(compensations, invoices, adjustments,
            receivables, users, mock(AuditService.class));
    private final Compensation comp = new Compensation();
    private final Invoice small = invoice(1L, 7L), exact = invoice(2L, 7L), other = invoice(3L, 8L);

    @BeforeEach
    void setUp() {
        ShipmentOrder order = new ShipmentOrder();
        order.setCustomer(customer(7L));
        Complaint c = new Complaint();
        c.setComplaintNo("CP1");
        c.setOrder(order);
        comp.setId(4L);
        comp.setComplaint(c);
        comp.setAmount(new BigDecimal("100000"));
        comp.setStatus(CompensationStatus.APPROVED);
        when(compensations.lockById(4L)).thenReturn(Optional.of(comp));
        when(compensations.findByStatusOrderById(CompensationStatus.APPROVED)).thenReturn(List.of(comp));
        when(receivables.listView(null, null, "ALL")).thenReturn(new ArReceivablesListView(null,
                List.of(item(small, "99999"), item(exact, "100000.00"), item(other, "900000")), true, List.of(), List.of()));
        for (Invoice i : List.of(small, exact, other)) when(invoices.lockById(i.getId())).thenReturn(Optional.of(i));
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(new UserAccount()));
    }

    @Test
    void offersOnlyInvoicesOfTheCustomerThatCoverTheAmount() {
        assertThat(service.unbooked().get(0).invoices()).extracting(i -> i.invoice().getId()).containsExactly(2L);
        assertThatThrownBy(() -> service.book("acc@test", 4L, 1L, "x")).hasMessageContaining("covers the compensation");
        assertThatThrownBy(() -> service.book("acc@test", 4L, 3L, "x")).hasMessageContaining("covers the compensation");
        verify(adjustments, never()).save(any());
    }

    @Test
    void bookingCreatesOneDecreaseThatNamesTheComplaint() {
        assertThatThrownBy(() -> service.book("acc@test", 4L, 2L, " ")).hasMessageContaining("Reason");
        service.book("acc@test", 4L, 2L, "Lost parcel");

        ArgumentCaptor<AdjustmentNote> n = ArgumentCaptor.forClass(AdjustmentNote.class);
        verify(adjustments).save(n.capture());
        assertThat(n.getValue().getDirection()).isEqualTo(AdjustmentDirection.DECREASE);
        assertThat(n.getValue().getAmount()).isEqualByComparingTo("100000");
        assertThat(n.getValue().getReason()).isEqualTo("CP1: Lost parcel");
        assertThat(comp.getStatus()).isEqualTo(CompensationStatus.ISSUED);
        assertThat(exact.getStatus()).isEqualTo(InvoiceStatus.PAID); // trừ hết số còn nợ
        assertThatThrownBy(() -> service.book("acc@test", 4L, 2L, "again")).hasMessageContaining("already booked");
    }

    private static ArInvoiceListItem item(Invoice i, String balance) {
        return new ArInvoiceListItem(i, BigDecimal.ZERO, new BigDecimal(balance), new BigDecimal(balance), false, false);
    }

    private static Invoice invoice(Long id, Long customerId) {
        Invoice i = new Invoice();
        i.setId(id);
        i.setInvoiceNo("INV" + id);
        i.setCustomer(customer(customerId));
        i.setStatus(InvoiceStatus.ISSUED);
        return i;
    }

    private static Customer customer(Long id) {
        Customer c = new Customer();
        c.setId(id);
        return c;
    }
}
