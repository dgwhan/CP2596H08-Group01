package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.PayrollAdjustmentView;
import com.example.logistics.accountant.dto.PayrollPeriodForm;
import com.example.logistics.accountant.dto.PayrollPeriodDetail;
import com.example.logistics.accountant.dto.PayrollLineDetail;
import com.example.logistics.accountant.dto.PayrollLineItemPage;
import com.example.logistics.accountant.dto.PayrollStaffDetail;
import com.example.logistics.accountant.dto.PayrollPeriodRow;
import com.example.logistics.accountant.dto.PayrollPeriodListView;
import com.example.logistics.accountant.dto.LatePayrollWork;
import com.example.logistics.accountant.repository.PayPolicyRepository;
import com.example.logistics.accountant.repository.PayrollActivityRepository;
import com.example.logistics.accountant.repository.PayrollAdjustmentRepository;
import com.example.logistics.accountant.repository.PayrollPeriodRepository;
import com.example.logistics.accountant.repository.PayrollLineRepository;
import com.example.logistics.accountant.repository.PayrollLineItemRepository;
import com.example.logistics.entities.PayrollAdjustment;
import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.PayrollLineItem;
import com.example.logistics.entities.PayrollPeriod;
import com.example.logistics.entities.enums.PayrollStatus;
import com.example.logistics.entities.enums.ItemType;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.accountant.repository.PayrollPeriodTotals;
import com.example.logistics.accountant.repository.PayrollLineActivityCounts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PayrollPeriodQueryService {
    private final PayrollPeriodRepository periods;
    private final PayrollLineRepository lines;
    private final PayrollLineItemRepository lineItems;
    private final PayPolicyRepository policies;
    private final PayrollActivityRepository activity;
    private final PayrollAdjustmentRepository adjustments;
    private final Clock payrollClock;

    @Transactional(readOnly = true)
    public List<PayrollPeriod> list() {
        return periods.findAllByOrderByFromDateDescIdDesc();
    }

    @Transactional(readOnly = true)
    public List<PayrollPeriodRow> listRows() {
        Map<Long, PayrollPeriodTotals> totals = lines.findPeriodTotals().stream()
                .collect(Collectors.toMap(PayrollPeriodTotals::getPeriodId, row -> row));
        return periods.findAllByOrderByFromDateDescIdDesc().stream()
                .map(period -> {
                    PayrollPeriodTotals total = totals.get(period.getId());
                    return new PayrollPeriodRow(period,
                            total == null ? 0 : total.getStaffCount(),
                            total == null ? BigDecimal.ZERO : total.getTotalNetPay(),
                            period.getCreatedBy() == null ? null : period.getCreatedBy().getEmail(),
                            period.getStatus() == PayrollStatus.CLOSED && period.getPayDate() != null
                                    && LocalDate.now(payrollClock).isAfter(period.getPayDate()));
                }).toList();
    }

    @Transactional(readOnly = true)
    public PayrollPeriodListView listView(PayrollStatus status, String type) {
        List<PayrollPeriodRow> allRows = listRows();
        List<PayrollPeriodRow> filtered = allRows.stream()
                .filter(row -> status == null || row.period().getStatus() == status)
                .filter(row -> type == null || type.isBlank() || row.period().getPeriodType().equalsIgnoreCase(type))
                .toList();
        BigDecimal netPayTotal = filtered.stream()
                .filter(row -> row.period().getCalculatedAt() != null
                        && row.period().getStatus() != PayrollStatus.CANCELLED)
                .map(PayrollPeriodRow::totalNetPay)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PayrollPeriodListView(filtered, !allRows.isEmpty(), filtered.size(),
                filtered.stream().mapToLong(PayrollPeriodRow::staffCount).sum(),
                filtered.stream().filter(row -> row.period().getCalculatedAt() == null
                        && row.period().getStatus() != PayrollStatus.CANCELLED).count(),
                netPayTotal, staffTypesWithPolicies());
    }

    @Transactional(readOnly = true)
    public PayrollPeriodDetail detail(Long periodId) {
        PayrollPeriod period = periods.findById(periodId)
                .orElseThrow(() -> new IllegalArgumentException("Payroll period not found."));
        List<PayrollLine> payrollLines = lines.findAllDetailsByPeriodId(periodId);
        Map<Long, PayrollLineActivityCounts> counts = lines.findActivityCounts(periodId, ItemType.ORDER, ItemType.TRIP)
                .stream().collect(Collectors.toMap(PayrollLineActivityCounts::getLineId, row -> row));
        List<Long> lineIds = payrollLines.stream().map(PayrollLine::getId).toList();
        DateTimeFormatter periodDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        Map<Long, List<PayrollAdjustmentView>> adjustmentsByLine = lineIds.isEmpty()
                ? Map.of()
                : adjustments.findByPayrollLineIdInOrderByIdAsc(lineIds).stream()
                        .collect(Collectors.groupingBy(
                                adj -> adj.getPayrollLine().getId(),
                                Collectors.mapping(adj -> toAdjustmentView(adj, periodDateFormat), Collectors.toList())));
        List<PayrollLineDetail> lineDetails = payrollLines.stream()
                .map(line -> {
                    PayrollLineActivityCounts count = counts.get(line.getId());
                    List<PayrollAdjustmentView> lineAdjustments = adjustmentsByLine.getOrDefault(line.getId(), List.of());
                    BigDecimal adjustmentTotal = lineAdjustments.stream()
                            .map(PayrollAdjustmentView::amount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    return new PayrollLineDetail(line,
                            count == null || count.getOrderCount() == null ? 0 : count.getOrderCount(),
                            count == null || count.getTripCount() == null ? 0 : count.getTripCount(),
                            adjustmentTotal,
                            lineAdjustments);
                }).toList();
        BigDecimal totalNetPay = payrollLines.stream().map(PayrollLine::getNetPay)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String createdByEmail = period.getCreatedBy() == null ? null : period.getCreatedBy().getEmail();
        return new PayrollPeriodDetail(period, lineDetails, totalNetPay, createdByEmail);
    }

    @Transactional(readOnly = true)
    public PayrollStaffDetail lineDetail(Long periodId, Long lineId) {
        PayrollLine line = lines.findDetailByIdAndPeriodId(lineId, periodId)
                .orElseThrow(() -> new IllegalArgumentException("Payroll staff line not found."));
        long orderCount = lineItems.countByLineIdAndType(lineId, ItemType.ORDER);
        long tripCount = lineItems.countByLineIdAndType(lineId, ItemType.TRIP);
        long otherCount = lineItems.countByLineIdAndTypeNotIn(lineId, List.of(ItemType.ORDER, ItemType.TRIP));
        DateTimeFormatter periodDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        List<PayrollAdjustmentView> lineAdjustments = adjustments.findByPayrollLineIdInOrderByIdAsc(List.of(lineId))
                .stream()
                .map(adj -> toAdjustmentView(adj, periodDateFormat))
                .toList();
        BigDecimal adjustmentTotal = lineAdjustments.stream()
                .map(PayrollAdjustmentView::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        PayrollLineDetail lineDetail = new PayrollLineDetail(
                line,
                orderCount,
                tripCount,
                adjustmentTotal,
                lineAdjustments);
        return new PayrollStaffDetail(line.getPeriod(), lineDetail, orderCount, tripCount, otherCount);
    }

    @Transactional(readOnly = true)
    public PayrollLineItemPage lineItemsPage(Long periodId, Long lineId, String category,
                                             String query, int page, int size) {
        if (lines.findDetailByIdAndPeriodId(lineId, periodId).isEmpty()) {
            throw new IllegalArgumentException("Payroll staff line not found.");
        }
        String normalizedCategory = category == null ? "ORDER" : category.trim().toUpperCase();
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase();
        String pattern = "%" + normalizedQuery + "%";
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        var pageable = org.springframework.data.domain.PageRequest.of(safePage, safeSize);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");

        var itemPage = switch (normalizedCategory) {
            case "TRIP" -> lineItems.findTripItemsPage(lineId, ItemType.TRIP, normalizedQuery, pattern, pageable);
            case "OTHER" -> lineItems.findOtherItemsPage(lineId, List.of(ItemType.ORDER, ItemType.TRIP), normalizedQuery, pattern, pageable);
            default -> {
                normalizedCategory = "ORDER";
                yield lineItems.findOrderItemsPage(lineId, ItemType.ORDER, normalizedQuery, pattern, pageable);
            }
        };

        List<PayrollLineItemPage.ItemRow> rows = itemPage.getContent().stream()
                .map(item -> toItemRow(item, fmt))
                .toList();
        return new PayrollLineItemPage(
                normalizedCategory,
                rows,
                itemPage.getNumber(),
                itemPage.getSize(),
                itemPage.getTotalElements(),
                itemPage.getTotalPages());
    }

    private static PayrollLineItemPage.ItemRow toItemRow(PayrollLineItem item, DateTimeFormatter fmt) {
        String policyDate = item.getPayPolicy() != null && item.getPayPolicy().getEffectiveFrom() != null
                ? fmt.format(item.getPayPolicy().getEffectiveFrom())
                : "—";
        if (item.getItemType() == ItemType.ORDER && item.getOrder() != null) {
            var order = item.getOrder();
            return new PayrollLineItemPage.ItemRow(
                    item.getId(),
                    item.getItemType().name(),
                    order.getWaybillNo(),
                    "#" + order.getId(),
                    order.getRecipientName(),
                    order.getDeliveryAddressLine(),
                    "",
                    order.getStatus() != null ? order.getStatus().name() : "—",
                    policyDate,
                    order.getCodAmount(),
                    item.getAmount());
        }
        if (item.getItemType() == ItemType.TRIP && item.getTrip() != null) {
            var trip = item.getTrip();
            return new PayrollLineItemPage.ItemRow(
                    item.getId(),
                    item.getItemType().name(),
                    trip.getTripCode() != null ? trip.getTripCode() : "Trip #" + trip.getId(),
                    trip.getTripType() != null ? trip.getTripType().name() : "—",
                    trip.getTripDate() != null ? fmt.format(trip.getTripDate()) : "—",
                    trip.getShiftCode() != null ? trip.getShiftCode() : "—",
                    "",
                    trip.getStatus() != null ? trip.getStatus().name() : "—",
                    policyDate,
                    null,
                    item.getAmount());
        }
        String ref = item.getOrder() != null ? item.getOrder().getWaybillNo()
                : (item.getTrip() != null && item.getTrip().getTripCode() != null ? item.getTrip().getTripCode()
                : (item.getIncident() != null ? "Incident #" + item.getIncident().getId() : "—"));
        return new PayrollLineItemPage.ItemRow(
                item.getId(),
                item.getItemType().name(),
                item.getItemType().name(),
                "",
                ref,
                "",
                "",
                item.getItemType().name(),
                policyDate,
                null,
                item.getAmount());
    }

    private static PayrollAdjustmentView toAdjustmentView(PayrollAdjustment adj, DateTimeFormatter fmt) {
        PayrollPeriod source = adj.getSourcePeriod();
        String sourceLabel = source == null
                ? null
                : fmt.format(source.getFromDate()) + " – " + fmt.format(source.getToDate());
        String createdByEmail = adj.getCreatedBy() == null ? null : adj.getCreatedBy().getEmail();
        return new PayrollAdjustmentView(
                adj.getId(),
                adj.getAmount(),
                adj.getReason(),
                source == null ? null : source.getId(),
                sourceLabel,
                createdByEmail);
    }

    @Transactional(readOnly = true)
    public String exportCsv(Long periodId) {
        PayrollPeriodDetail detail = detail(periodId);
        StringBuilder csv = new StringBuilder("\uFEFFStaff,Staff type,Orders,Trips,Order pay,Trip pay,Bonus,Allowance,Penalties,Adjustments,Net pay\r\n");
        boolean calculated = detail.period().getCalculatedAt() != null;
        for (var entry : detail.lines()) {
            PayrollLine line = entry.line();
            csv.append(csvValue(line.getStaff().getUser().getEmail())).append(',')
                    .append(csvValue(line.getStaff().getStaffType().name())).append(',')
                    .append(calculated ? entry.orderCount() : "").append(',')
                    .append(calculated ? entry.tripCount() : "").append(',')
                    .append(calculated ? csvValue(line.getOrderAmount().toPlainString()) : "").append(',')
                    .append(calculated ? csvValue(line.getTripAmount().toPlainString()) : "").append(',')
                    .append(calculated ? csvValue(line.getBonusAmount().toPlainString()) : "").append(',')
                    .append(calculated ? csvValue(line.getAllowanceAmount().toPlainString()) : "").append(',')
                    .append(calculated ? csvValue(line.getPenaltyAmount().toPlainString()) : "").append(',')
                    .append(csvValue(entry.adjustmentTotal().toPlainString())).append(',')
                    .append(calculated ? csvValue(line.getNetPay().toPlainString()) : "").append("\r\n");
        }
        return csv.toString();
    }

    private static String csvValue(String value) {
        String safe = value == null ? "" : value;
        if (!safe.isEmpty() && "=+-@\t".indexOf(safe.charAt(0)) >= 0) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    @Transactional(readOnly = true)
    public java.util.Set<StaffType> staffTypesWithPolicies() {
        return policies.findStaffTypesWithPolicies().stream()
                .filter(type -> type == StaffType.DRIVER || type == StaffType.DELIVERY)
                .collect(java.util.stream.Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public List<LatePayrollWork> lateRecordedWork() {
        return activity.lateRecordedWork();
    }

    public boolean canClosePeriod(PayrollPeriod period) {
        return !LocalDate.now(payrollClock).isBefore(period.getFromDate().plusMonths(1).withDayOfMonth(5));
    }

}
