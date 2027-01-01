package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.MyPayslip;
import com.example.logistics.accountant.dto.MyPayslipItems;
import com.example.logistics.accountant.repository.PayrollAdjustmentRepository;
import com.example.logistics.accountant.repository.PayrollLineItemRepository;
import com.example.logistics.accountant.repository.PayrollLineRepository;
import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.PayrollLineItem;
import com.example.logistics.entities.enums.ItemType;
import com.example.logistics.entities.enums.PayrollStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MyPayslipService {
    private static final List<PayrollStatus> PUBLISHED = List.of(PayrollStatus.CLOSED, PayrollStatus.PAID);
    private final PayrollLineRepository lines;
    private final PayrollAdjustmentRepository adjustments;
    private final PayrollLineItemRepository lineItems;

    @Transactional(readOnly = true)
    public Optional<MyPayslipItems> items(Long staffId, Long id, int page, int size) {
        if (lines.findMyPayslip(id, staffId, PUBLISHED).isEmpty()) return Optional.empty();
        var result = lineItems.findPayslipItems(id, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))));
        return Optional.of(new MyPayslipItems(result.getContent().stream().map(this::itemView).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages()));
    }

    private MyPayslipItems.Row itemView(PayrollLineItem item) {
        String reference = item.getOrder() != null ? item.getOrder().getWaybillNo()
                : item.getTrip() != null ? item.getTrip().getTripCode()
                : item.getIncident() != null ? "Incident #" + item.getIncident().getId() : "Period rules";
        if (reference == null) reference = "—";
        var type = item.getItemType();
        boolean deduction = type == ItemType.PENALTY || type == ItemType.PENALTY_LATE
                || type == ItemType.PENALTY_FAIL || type == ItemType.PENALTY_VIOLATION;
        var policy = item.getPayPolicy();
        return new MyPayslipItems.Row(item.getId(), type, reference,
                policy == null ? null : policy.getEffectiveFrom(), item.getAmount(),
                deduction ? item.getAmount().negate() : item.getAmount());
    }

    @Transactional(readOnly = true)
    public MyPayslip.Page list(Long staffId, int page, int size) {
        var result = lines.findMyPayslips(staffId, PUBLISHED,
                PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))));
        // Load adjustments in one query for the page.
        var ids = result.getContent().stream().map(PayrollLine::getId).toList();
        var grouped = ids.isEmpty() ? java.util.Map.<Long, List<com.example.logistics.entities.PayrollAdjustment>>of()
                : adjustments.findByPayrollLineIdInOrderByIdAsc(ids).stream()
                    .collect(java.util.stream.Collectors.groupingBy(a -> a.getPayrollLine().getId()));
        var rows = result.getContent().stream()
                .map(line -> toView(line, grouped.getOrDefault(line.getId(), List.of()))).toList();
        return new MyPayslip.Page(rows, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public Optional<MyPayslip> detail(Long staffId, Long id) {
        return lines.findMyPayslip(id, staffId, PUBLISHED)
                .map(line -> toView(line, adjustments.findByPayrollLineIdInOrderByIdAsc(List.of(line.getId()))));
    }

    private MyPayslip toView(PayrollLine line, List<com.example.logistics.entities.PayrollAdjustment> entries) {
        var items = entries.stream().map(a -> new MyPayslip.Adjustment(a.getAmount(), a.getReason())).toList();
        var total = items.stream().map(MyPayslip.Adjustment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        var period = line.getPeriod();
        String status = line.getPaidAt() != null || line.getNetPay().signum() == 0 && period.getStatus() == PayrollStatus.PAID
                ? "PAID" : "AWAITING_PAYMENT";
        return new MyPayslip(line.getId(), period.getId(), period.getFromDate(), period.getToDate(),
                period.getPayDate(), period.getStatus(), status, line.getOrderAmount(), line.getTripAmount(),
                line.getBonusAmount(), line.getAllowanceAmount(), line.getPenaltyAmount(), total,
                line.getNetPay(), line.getPaidAt(), line.getPaymentMethod(), items);
    }
}
