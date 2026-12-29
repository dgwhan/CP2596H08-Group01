package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.PayrollLineActivityCounts;
import com.example.logistics.accountant.repository.PayrollLineRepository;
import com.example.logistics.entities.CodCollection;
import com.example.logistics.entities.Compensation;
import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.OrderStatusHistory;
import com.example.logistics.entities.PricingZone;
import com.example.logistics.entities.ReconciliationStatement;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.CodStatus;
import com.example.logistics.entities.enums.CompensationStatus;
import com.example.logistics.entities.enums.ItemType;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.PayrollStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.entities.enums.StatementStatus;
import com.example.logistics.pricing.repository.PricingZoneRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FinanceOverviewService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yy");

    private final EntityManager entityManager;
    private final PricingZoneRepository zones;
    private final PayrollLineRepository payrollLines;
    private final ArReceivablesReportService receivables;

    public record MonthPoint(String label, BigDecimal revenue, BigDecimal labor, BigDecimal compensation,
                             int revenueHeight, int laborHeight, int compensationHeight) {}
    public record Breakdown(String label, BigDecimal amount, int width) {}
    public record AgePoint(String label, BigDecimal amount, BigDecimal share) {}
    public record PayrollPoint(String employee, String period, long orders, BigDecimal amount, int width) {}
    public record CodFlow(BigDecimal collected, BigDecimal pending, BigDecimal handedIn,
                          BigDecimal awaitingReconciliation, BigDecimal awaitingPayment) {}
    public record Dashboard(LocalDate from, LocalDate to, Long regionId, String service,
                            List<PricingZone> zones, List<MonthPoint> months,
                            BigDecimal revenue, BigDecimal expenses, BigDecimal net,
                            BigDecimal receivables, BigDecimal agedReceivables,
                            List<Breakdown> regions, List<Breakdown> services,
                            CodFlow cod, List<AgePoint> aging, List<PayrollPoint> payroll) {}

    @Transactional(readOnly = true)
    public Dashboard load(LocalDate from, LocalDate to, Long regionId, String serviceName) {
        LocalDate today = LocalDate.now(ZONE);
        LocalDate end = to == null ? today : to;
        LocalDate start = from == null ? end.minusMonths(5).withDayOfMonth(1) : from;
        if (start.isAfter(end)) {
            LocalDate swap = start;
            start = end;
            end = swap;
        }
        if (regionId != null && zones.findById(regionId).isEmpty()) regionId = null;
        ServiceType service = parseService(serviceName);
        String selectedService = service == null ? "" : service.name();

        StringBuilder orderJpql = new StringBuilder("""
                select h from OrderStatusHistory h join fetch h.order o join fetch o.toZone z
                where h.toStatus = :delivered and h.changedAt >= :from and h.changedAt < :to
                """);
        if (regionId != null) orderJpql.append(" and z.id = :zoneId");
        if (service != null) orderJpql.append(" and o.serviceType = :service");
        orderJpql.append(" order by h.changedAt, o.id");
        TypedQuery<OrderStatusHistory> orderQuery = entityManager.createQuery(orderJpql.toString(), OrderStatusHistory.class)
                .setParameter("delivered", OrderStatus.DELIVERED)
                .setParameter("from", instantFrom(start)).setParameter("to", instantTo(end));
        if (regionId != null) orderQuery.setParameter("zoneId", regionId);
        if (service != null) orderQuery.setParameter("service", service);
        List<OrderStatusHistory> deliveries = orderQuery.getResultList();

        Map<YearMonth, BigDecimal> revenueByMonth = new LinkedHashMap<>();
        Map<String, BigDecimal> revenueByRegion = new LinkedHashMap<>();
        Map<String, BigDecimal> revenueByService = new LinkedHashMap<>();
        BigDecimal revenue = BigDecimal.ZERO;
        for (OrderStatusHistory delivery : deliveries) {
            ShipmentOrder order = delivery.getOrder();
            BigDecimal amount = zero(order.getTotalFee());
            revenue = revenue.add(amount);
            revenueByMonth.merge(YearMonth.from(delivery.getChangedAt().atZone(ZONE)), amount, BigDecimal::add);
            revenueByRegion.merge(order.getToZone().getName(), amount, BigDecimal::add);
            String label = order.getServiceType() == ServiceType.EXPRESS ? "Express" : "Standard";
            revenueByService.merge(label, amount, BigDecimal::add);
        }

        Instant instantFrom = instantFrom(start);
        Instant instantTo = instantTo(end);
        List<Compensation> approvedCompensations = entityManager.createQuery("""
                select c from Compensation c join fetch c.complaint complaint
                where c.status = :status and complaint.createdAt >= :from and complaint.createdAt < :to
                """, Compensation.class)
                .setParameter("status", CompensationStatus.APPROVED)
                .setParameter("from", instantFrom).setParameter("to", instantTo).getResultList();
        Map<YearMonth, BigDecimal> compensationByMonth = new LinkedHashMap<>();
        BigDecimal compensationTotal = BigDecimal.ZERO;
        for (Compensation compensation : approvedCompensations) {
            BigDecimal amount = zero(compensation.getAmount());
            compensationTotal = compensationTotal.add(amount);
            YearMonth month = YearMonth.from(compensation.getComplaint().getCreatedAt().atZone(ZONE));
            compensationByMonth.merge(month, amount, BigDecimal::add);
        }

        List<PayrollLine> finalizedPayroll = entityManager.createQuery("""
                select line from PayrollLine line join fetch line.period period
                  join fetch line.staff staff left join fetch staff.user
                where period.status in :statuses and period.toDate between :from and :to
                order by line.netPay desc
                """, PayrollLine.class)
                .setParameter("statuses", List.of(PayrollStatus.APPROVED, PayrollStatus.PAID, PayrollStatus.CLOSED))
                .setParameter("from", start).setParameter("to", end).getResultList();
        BigDecimal laborTotal = BigDecimal.ZERO;
        Map<YearMonth, BigDecimal> laborByMonth = new LinkedHashMap<>();
        Map<Long, Long> orderCounts = new HashMap<>();
        for (PayrollLine line : finalizedPayroll) {
            BigDecimal amount = zero(line.getNetPay());
            laborTotal = laborTotal.add(amount);
            laborByMonth.merge(YearMonth.from(line.getPeriod().getToDate()), amount, BigDecimal::add);
        }
        List<Long> periodIds = finalizedPayroll.stream().map(line -> line.getPeriod().getId()).distinct().toList();
        for (Long periodId : periodIds) {
            for (PayrollLineActivityCounts count : payrollLines.findActivityCounts(periodId, ItemType.ORDER, ItemType.TRIP)) {
                orderCounts.put(count.getLineId(), count.getOrderCount() == null ? 0L : count.getOrderCount());
            }
        }
        List<PayrollLine> topPayrollLines = finalizedPayroll.stream().limit(5).toList();
        BigDecimal maxPayrollLine = topPayrollLines.stream().map(line -> zero(line.getNetPay()))
                .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        List<PayrollPoint> payroll = topPayrollLines.stream()
                .map(line -> new PayrollPoint(
                        employeeName(line),
                        YearMonth.from(line.getPeriod().getToDate()).format(MONTH_LABEL),
                        orderCounts.getOrDefault(line.getId(), 0L), million(line.getNetPay()),
                        height(line.getNetPay(), maxPayrollLine)))
                .toList();

        List<AgePoint> aging = new ArrayList<>();
        var agingRows = receivables.aging(null, end);
        BigDecimal receivableTotal = BigDecimal.ZERO;
        BigDecimal agedTotal = BigDecimal.ZERO;
        for (var row : agingRows) {
            receivableTotal = receivableTotal.add(row.total());
            agedTotal = agedTotal.add(row.days31To60()).add(row.days61To90()).add(row.over90());
        }
        BigDecimal finalReceivableTotal = receivableTotal;
        Map<String, BigDecimal> ageBuckets = new LinkedHashMap<>();
        ageBuckets.put("0–30 days", agingRows.stream().map(row -> row.days0To30()).reduce(BigDecimal.ZERO, BigDecimal::add));
        ageBuckets.put("31–60 days", agingRows.stream().map(row -> row.days31To60()).reduce(BigDecimal.ZERO, BigDecimal::add));
        ageBuckets.put("61–90 days", agingRows.stream().map(row -> row.days61To90()).reduce(BigDecimal.ZERO, BigDecimal::add));
        ageBuckets.put("Over 90 days", agingRows.stream().map(row -> row.over90()).reduce(BigDecimal.ZERO, BigDecimal::add));
        ageBuckets.forEach((label, amount) -> aging.add(new AgePoint(label, million(amount),
                finalReceivableTotal.signum() == 0 ? BigDecimal.ZERO : amount.multiply(BigDecimal.valueOf(100))
                        .divide(finalReceivableTotal, 1, RoundingMode.HALF_UP))));

        StringBuilder codJpql = new StringBuilder("""
                select c from CodCollection c join fetch c.order o join fetch o.toZone z
                where c.collectedAt >= :from and c.collectedAt < :to
                """);
        if (regionId != null) codJpql.append(" and z.id = :zoneId");
        if (service != null) codJpql.append(" and o.serviceType = :service");
        TypedQuery<CodCollection> codQuery = entityManager.createQuery(codJpql.toString(), CodCollection.class)
                .setParameter("from", instantFrom).setParameter("to", instantTo);
        if (regionId != null) codQuery.setParameter("zoneId", regionId);
        if (service != null) codQuery.setParameter("service", service);
        List<CodCollection> codRows = codQuery.getResultList();
        BigDecimal collected = BigDecimal.ZERO;
        BigDecimal pending = BigDecimal.ZERO;
        BigDecimal handed = BigDecimal.ZERO;
        BigDecimal awaitingRecon = BigDecimal.ZERO;
        for (CodCollection row : codRows) {
            BigDecimal amount = zero(row.getCollectedAmount());
            collected = collected.add(amount);
            if (row.getStatus() == CodStatus.PENDING) pending = pending.add(amount);
            if (row.getStatus() == CodStatus.REMITTED || row.getStatus() == CodStatus.RECONCILED) handed = handed.add(amount);
            if (row.getStatus() == CodStatus.REMITTED) awaitingRecon = awaitingRecon.add(amount);
        }
        List<ReconciliationStatement> awaitingPaymentRows = entityManager.createQuery("""
                select s from ReconciliationStatement s
                where s.status = :status and s.periodTo between :from and :to
                """, ReconciliationStatement.class)
                .setParameter("status", StatementStatus.CLOSED).setParameter("from", start).setParameter("to", end)
                .getResultList();
        BigDecimal awaitingPayment = awaitingPaymentRows.stream().map(ReconciliationStatement::getNetPayable)
                .filter(amount -> amount.signum() > 0).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<MonthPoint> months = buildMonths(start, end, revenueByMonth, laborByMonth, compensationByMonth);
        BigDecimal expenses = laborTotal.add(compensationTotal);
        return new Dashboard(start, end, regionId, selectedService, zones.findAllByOrderByCodeAsc(), months,
                million(revenue), million(expenses), million(revenue.subtract(expenses)), million(receivableTotal),
                million(agedTotal), breakdown(revenueByRegion), breakdown(revenueByService),
                new CodFlow(million(collected), million(pending), million(handed), million(awaitingRecon), million(awaitingPayment)),
                List.copyOf(aging), payroll);
    }

    private static List<MonthPoint> buildMonths(LocalDate from, LocalDate to, Map<YearMonth, BigDecimal> revenue,
                                                 Map<YearMonth, BigDecimal> labor,
                                                 Map<YearMonth, BigDecimal> compensation) {
        List<YearMonth> periods = new ArrayList<>();
        for (YearMonth month = YearMonth.from(from); !month.isAfter(YearMonth.from(to)); month = month.plusMonths(1)) {
            periods.add(month);
        }
        BigDecimal max = periods.stream().flatMap(month -> List.of(revenue.getOrDefault(month, BigDecimal.ZERO),
                        labor.getOrDefault(month, BigDecimal.ZERO), compensation.getOrDefault(month, BigDecimal.ZERO)).stream())
                .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        return periods.stream().map(month -> {
            BigDecimal r = revenue.getOrDefault(month, BigDecimal.ZERO);
            BigDecimal l = labor.getOrDefault(month, BigDecimal.ZERO);
            BigDecimal c = compensation.getOrDefault(month, BigDecimal.ZERO);
            return new MonthPoint(month.format(MONTH_LABEL), million(r), million(l), million(c),
                    height(r, max), height(l, max), height(c, max));
        }).toList();
    }

    private static List<Breakdown> breakdown(Map<String, BigDecimal> values) {
        BigDecimal max = values.values().stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        return values.entrySet().stream().map(entry -> new Breakdown(entry.getKey(), million(entry.getValue()),
                        max.signum() == 0 ? 0 : entry.getValue().multiply(BigDecimal.valueOf(100))
                                .divide(max, 0, RoundingMode.HALF_UP).intValue()))
                .sorted(Comparator.comparing(Breakdown::amount).reversed()).toList();
    }

    private static int height(BigDecimal amount, BigDecimal max) {
        return max.signum() == 0 ? 0 : amount.multiply(BigDecimal.valueOf(100))
                .divide(max, 0, RoundingMode.HALF_UP).intValue();
    }

    private static BigDecimal million(BigDecimal amount) {
        return zero(amount).divide(MILLION, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount;
    }

    private static String employeeName(PayrollLine line) {
        if (line.getStaff().getFullName() != null && !line.getStaff().getFullName().isBlank()) {
            return line.getStaff().getFullName();
        }
        if (line.getStaff().getUser() != null && line.getStaff().getUser().getEmail() != null) {
            return line.getStaff().getUser().getEmail();
        }
        return line.getStaff().getEmployeeCode();
    }

    private static Instant instantFrom(LocalDate day) {
        return day.atStartOfDay(ZONE).toInstant();
    }

    private static Instant instantTo(LocalDate day) {
        return day.plusDays(1).atStartOfDay(ZONE).toInstant();
    }

    private static ServiceType parseService(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return ServiceType.valueOf(value.strip().toUpperCase());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
