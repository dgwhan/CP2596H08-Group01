package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.PayrollAdjustmentRepository;
import com.example.logistics.accountant.repository.PayrollLineRepository;
import com.example.logistics.accountant.repository.PayrollLineItemRepository;
import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.PayrollLineItem;
import com.example.logistics.entities.PayrollPeriod;
import com.example.logistics.entities.enums.ItemType;
import com.example.logistics.entities.enums.PayrollStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class MyPayslipServiceTest {
    private final PayrollLineRepository lines = mock(PayrollLineRepository.class);
    private final PayrollAdjustmentRepository adjustments = mock(PayrollAdjustmentRepository.class);
    private final PayrollLineItemRepository items = mock(PayrollLineItemRepository.class);
    private final MyPayslipService service = new MyPayslipService(lines, adjustments, items);
    private final List<PayrollStatus> published = List.of(PayrollStatus.CLOSED, PayrollStatus.PAID);

    @Test
    void listsOnlyPublishedLinesForStaffWithBoundedPageSize() {
        var period = new PayrollPeriod();
        period.setId(2L);
        period.setStatus(PayrollStatus.CLOSED);
        var line = new PayrollLine();
        line.setId(3L);
        line.setPeriod(period);
        line.setNetPay(new BigDecimal("1200000"));
        var request = PageRequest.of(1, 100);
        when(lines.findMyPayslips(7L, published, request))
                .thenReturn(new PageImpl<>(List.of(line), request, 101));
        when(adjustments.findByPayrollLineIdInOrderByIdAsc(List.of(3L))).thenReturn(List.of());
        var page = service.list(7L, 1, 500);
        assertThat(page.totalElements()).isEqualTo(101);
        assertThat(page.content().get(0).paymentStatus()).isEqualTo("AWAITING_PAYMENT");
        verify(lines).findMyPayslips(7L, published, request);
    }

    @Test
    void detailUsesStaffAndPublishedStatuses() {
        when(lines.findMyPayslip(3L, 7L, published)).thenReturn(Optional.empty());
        assertThat(service.detail(7L, 3L)).isEmpty();
        verifyNoInteractions(adjustments);
    }

    @Test
    void activityShowsPenaltiesAsDeductions() {
        var penalty = new PayrollLineItem();
        penalty.setItemType(ItemType.PENALTY_LATE);
        penalty.setAmount(new BigDecimal("25000"));
        when(lines.findMyPayslip(3L, 7L, published)).thenReturn(Optional.of(new PayrollLine()));
        when(items.findPayslipItems(3L, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(penalty), PageRequest.of(0, 20), 1));
        var result = service.items(7L, 3L, 0, 20).orElseThrow();
        assertThat(result.content().getFirst().contribution()).isEqualByComparingTo("-25000");
    }
}
