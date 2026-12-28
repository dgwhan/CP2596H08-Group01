package com.example.logistics.complaint;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.complaint.dto.ComplaintForm;
import com.example.logistics.complaint.repository.*;
import com.example.logistics.complaint.service.ComplaintResolved;
import com.example.logistics.complaint.service.ComplaintService;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.order.service.ComplaintWindow;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ComplaintServiceTest {
    private final ComplaintRepository complaints = mock(ComplaintRepository.class);
    private final ComplaintEvidenceRepository evidence = mock(ComplaintEvidenceRepository.class);
    private final CompensationRepository compensations = mock(CompensationRepository.class);
    private final ShipmentOrderRepository orders = mock(ShipmentOrderRepository.class);
    private final OrderStatusHistoryRepository orderHistory = mock(OrderStatusHistoryRepository.class);
    private final SenderService senders = mock(SenderService.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final DocumentStore documents = mock(DocumentStore.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ComplaintWindow window = new ComplaintWindow(orders, orderHistory);
    private final ComplaintService service = new ComplaintService(complaints, evidence,
            mock(ComplaintHistoryRepository.class), compensations, orders, window, senders, users, documents,
            mock(AuditService.class), events);
    private final Customer me = new Customer();
    private final ShipmentOrder order = new ShipmentOrder();

    @BeforeEach
    void setUp() {
        me.setId(1L);
        me.setEmail("contact@test");
        order.setId(5L);
        order.setCustomer(me);
        order.setStatus(OrderStatus.IN_TRANSIT);
        when(senders.current("me@test")).thenReturn(me);
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(new UserAccount()));
        when(orders.lockByWaybillNo("KG1")).thenReturn(Optional.of(order));
        when(complaints.nextComplaintNo()).thenReturn("CP1");
        when(documents.save(any())).thenReturn("a.png");
    }

    @Test
    void deliveredOrderFollowsTheContractDeadlineAndOthersHaveNone() {
        assertThat(window.problem(order)).isNull();
        order.setStatus(OrderStatus.PENDING);
        assertThat(window.problem(order)).contains("not accepted");

        deliveredDaysAgo(3);
        order.setContract(new Contract());
        when(orders.complaintDeadlineDays(5L)).thenReturn((short) 3);
        assertThat(window.problem(order)).isNull(); // ngày cuối vẫn được
        deliveredDaysAgo(4);
        assertThat(window.problem(order)).contains("3-day");
        order.setContract(null); // không hợp đồng: mặc định 7 ngày
        assertThat(window.problem(order)).isNull();
        deliveredDaysAgo(8);
        assertThatThrownBy(() -> submit(ComplaintType.DAMAGED, 0)).hasMessageContaining("has ended");
    }

    @Test
    void onlyOneOpenComplaintOfATypeAndOnlyOnOwnOrders() {
        when(complaints.existsByOrderIdAndComplaintTypeAndStatus(5L, ComplaintType.LOST, ComplaintStatus.OPEN)).thenReturn(true);
        assertThatThrownBy(() -> submit(ComplaintType.LOST, 0)).hasMessageContaining("already has an open complaint");
        assertThat(submit(ComplaintType.DELAYED, 0)).isEqualTo("CP1");

        Customer other = new Customer();
        other.setId(2L);
        order.setCustomer(other);
        assertThatThrownBy(() -> submit(ComplaintType.DAMAGED, 0)).hasMessageContaining("not found");
    }

    @Test
    void atMostThreeFilesAndEmptyFileInputIsIgnored() {
        assertThatThrownBy(() -> submit(ComplaintType.LOST, 4)).hasMessageContaining("at most 3");
        verify(documents, never()).save(any());
        submit(ComplaintType.LOST, 3);
        verify(evidence, times(3)).save(any());
        service.submit("me@test", "KG1", form(ComplaintType.LOST),
                List.of(new MockMultipartFile("files", new byte[0])));
        verify(evidence, times(3)).save(any());
    }

    @Test
    void codComplaintHoldsTheOrderUntilResolved() {
        submit(ComplaintType.DELAYED, 0);
        verify(orders, never()).setHoldFromRecon(anyLong(), anyBoolean());
        submit(ComplaintType.COD_MISMATCH, 0);
        verify(orders).setHoldFromRecon(5L, true);

        existing(ComplaintType.COD_MISMATCH);
        service.reject("admin@test", "CP1", "COD matches");
        verify(orders).setHoldFromRecon(5L, false);
        verify(events).publishEvent(new ComplaintResolved("contact@test", "CP1", "Rejected. COD matches"));
    }

    @Test
    void acceptedAmountIsAtMostTheClaimAndTheResultIsFinal() {
        Complaint c = existing(ComplaintType.LOST);
        assertThatThrownBy(() -> service.accept("admin@test", "CP1", new BigDecimal("500001"))).hasMessageContaining("more than the claim");
        assertThatThrownBy(() -> service.accept("admin@test", "CP1", new BigDecimal("-1"))).hasMessageContaining("whole number");
        assertThatThrownBy(() -> service.accept("admin@test", "CP1", null)).hasMessageContaining("whole number");
        assertThatThrownBy(() -> service.reject("admin@test", "CP1", " ")).hasMessageContaining("Reason");
        assertThat(c.getStatus()).isEqualTo(ComplaintStatus.OPEN);

        service.accept("admin@test", "CP1", new BigDecimal("300000"));
        assertThat(c.getStatus()).isEqualTo(ComplaintStatus.RESOLVED);
        ArgumentCaptor<Compensation> saved = ArgumentCaptor.forClass(Compensation.class);
        verify(compensations).save(saved.capture());
        assertThat(saved.getValue().getAmount()).isEqualByComparingTo("300000");
        assertThat(saved.getValue().getStatus()).isEqualTo(CompensationStatus.APPROVED);
        assertThatThrownBy(() -> service.reject("admin@test", "CP1", "x")).hasMessageContaining("already resolved");
    }

    @Test
    void acceptingWithoutMoneyLeavesNothingToBook() {
        existing(ComplaintType.DELAYED);
        service.accept("admin@test", "CP1", BigDecimal.ZERO);
        verifyNoInteractions(compensations);
    }

    private Complaint existing(ComplaintType type) {
        Complaint c = new Complaint();
        c.setId(9L);
        c.setComplaintNo("CP1");
        c.setOrder(order);
        c.setComplaintType(type);
        c.setClaimAmount(new BigDecimal("500000"));
        c.setStatus(ComplaintStatus.OPEN);
        when(complaints.lockByComplaintNo("CP1")).thenReturn(Optional.of(c));
        return c;
    }

    private void deliveredDaysAgo(int days) {
        order.setStatus(OrderStatus.DELIVERED);
        OrderStatusHistory h = new OrderStatusHistory();
        h.setChangedAt(Instant.now().minus(Duration.ofDays(days)));
        when(orderHistory.findFirstByOrderIdAndToStatusOrderByIdDesc(5L, OrderStatus.DELIVERED)).thenReturn(Optional.of(h));
    }

    private String submit(ComplaintType type, int files) {
        MultipartFile f = new MockMultipartFile("files", "a.png", "image/png", new byte[]{1});
        return service.submit("me@test", "KG1", form(type), Collections.nCopies(files, f));
    }

    private static ComplaintForm form(ComplaintType type) {
        ComplaintForm f = new ComplaintForm();
        f.setType(type);
        f.setDescription("Broken box");
        f.setClaimAmount(new BigDecimal("500000"));
        return f;
    }
}
