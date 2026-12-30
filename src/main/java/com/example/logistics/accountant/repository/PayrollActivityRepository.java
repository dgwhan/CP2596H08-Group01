package com.example.logistics.accountant.repository;

import com.example.logistics.accountant.service.PayrollCalculator.CompletedTrip;
import com.example.logistics.accountant.service.PayrollCalculator.DeliveredOrder;
import com.example.logistics.accountant.service.PayrollCalculator.FaultyFailure;
import com.example.logistics.accountant.dto.LatePayrollWork;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Read-only queries for the delivery and trip activity used to calculate payroll. */
@Repository
@RequiredArgsConstructor
public class PayrollActivityRepository {
    public record PayrollWorkActivity(Long staffId, String type, Long activityId, LocalDate workDate,
                                      boolean remote, boolean late) {}
    public record AdjustmentTotal(Long lineId, BigDecimal total) {}
    /** Failure reasons that count as the staff member's fault. */
    private static final List<String> STAFF_FAULT_REASONS = List.of("DAMAGED");

    /** Attempt date in Vietnam time. */
    private static final String LOCAL_DATE = "cast(a.attempted_at at time zone 'Asia/Ho_Chi_Minh' as date)";

    private static final String DELIVERED_ORDERS_SQL = """
            select o.id, %1$s as work_date, w.is_remote,
                   coalesce(a.attempted_at > o.promised_delivery_at, false) as late
              from delivery_attempt a
              join shipment_order o on o.id = a.order_id
              join ward_catalog w on w.id = o.delivery_ward_id
             where a.result = 'SUCCESS'
               and o.status = 'DELIVERED'
               and coalesce(o.delivered_by, a.staff_id) = :staffId
               and %1$s between :from and :to
             order by a.attempted_at
            """.formatted(LOCAL_DATE);

    private static final String COMPLETED_TRIPS_SQL = """
            select id, trip_date
              from trip
             where status = 'COMPLETED'
               and (primary_staff_id = :staffId or assistant_staff_id = :staffId)
               and trip_date between :from and :to
             order by trip_date, id
            """;

    private static final String FAULTY_FAILURES_SQL = """
            select a.order_id, %1$s as work_date
              from delivery_attempt a
             where a.result = 'FAILED'
               and a.staff_id = :staffId
               and cast(a.fail_reason as text) in (:reasons)
               and %1$s between :from and :to
             order by a.attempted_at
            """.formatted(LOCAL_DATE);

    private static final String ACTIVE_STAFF_IDS_SQL = """
            select coalesce(o.delivered_by, a.staff_id)
              from delivery_attempt a
              join shipment_order o on o.id = a.order_id
             where a.result = 'SUCCESS'
               and o.status = 'DELIVERED'
               and %1$s between :from and :to
             union
            select primary_staff_id
              from trip
             where status = 'COMPLETED'
               and primary_staff_id is not null
               and trip_date between :from and :to
             union
            select assistant_staff_id
              from trip
             where status = 'COMPLETED'
               and assistant_staff_id is not null
               and trip_date between :from and :to
             union
            select a.staff_id
              from delivery_attempt a
             where a.result = 'FAILED'
               and %1$s between :from and :to
            """.formatted(LOCAL_DATE);

    private static final String ADJUSTMENT_TOTAL_SQL = """
            select coalesce(sum(amount), 0)
              from payroll_adjustment
             where payroll_line_id = :id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    /** Returns the orders the staff member delivered successfully in the date range. */
    public List<DeliveredOrder> deliveredOrders(Long staffId, LocalDate from, LocalDate to) {
        return jdbc.query(DELIVERED_ORDERS_SQL, params(staffId, from, to), (rs, n) -> new DeliveredOrder(
                rs.getLong("id"), rs.getObject("work_date", LocalDate.class),
                rs.getBoolean("is_remote"), rs.getBoolean("late")));
    }

    /** Returns the completed trips the staff member joined as primary or assistant. */
    public List<CompletedTrip> completedTrips(Long staffId, LocalDate from, LocalDate to) {
        return jdbc.query(COMPLETED_TRIPS_SQL, params(staffId, from, to), (rs, n) ->
                new CompletedTrip(rs.getLong("id"), rs.getObject("trip_date", LocalDate.class)));
    }

    /** Returns the failed attempts caused by the staff member in the date range. */
    public List<FaultyFailure> faultyFailures(Long staffId, LocalDate from, LocalDate to) {
        MapSqlParameterSource params = params(staffId, from, to).addValue("reasons", STAFF_FAULT_REASONS);
        return jdbc.query(FAULTY_FAILURES_SQL, params, (rs, n) ->
                new FaultyFailure(rs.getLong("order_id"), rs.getObject("work_date", LocalDate.class)));
    }

    /** Staff who delivered an order or completed a trip in the range, even if their account is now locked. */
    public List<Long> activeStaffIds(LocalDate from, LocalDate to) {
        MapSqlParameterSource params = new MapSqlParameterSource("from", from).addValue("to", to);
        return jdbc.queryForList(ACTIVE_STAFF_IDS_SQL, params, Long.class);
    }

    /** Loads all order, trip, and fault work for a period in one query. */
    public List<PayrollWorkActivity> payrollActivities(List<Long> staffIds, LocalDate from, LocalDate to) {
        if (staffIds.isEmpty()) return List.of();
        String sql = """
                select coalesce(orders.delivered_by, attempt.staff_id) as staff_id, 'ORDER' as type,
                       orders.id as activity_id, cast(attempt.attempted_at at time zone 'Asia/Ho_Chi_Minh' as date) as work_date, ward.is_remote as remote,
                       coalesce(attempt.attempted_at > orders.promised_delivery_at, false) as late
                  from delivery_attempt attempt
                  join shipment_order orders on orders.id = attempt.order_id
                  join ward_catalog ward on ward.id = orders.delivery_ward_id
                 where attempt.result = 'SUCCESS' and orders.status = 'DELIVERED'
                   and coalesce(orders.delivered_by, attempt.staff_id) in (:staffIds)
                   and cast(attempt.attempted_at at time zone 'Asia/Ho_Chi_Minh' as date) between :from and :to
                union all
                select trip.primary_staff_id, 'TRIP', trip.id, trip.trip_date, false, false
                  from trip where trip.status = 'COMPLETED'
                   and trip.primary_staff_id in (:staffIds) and trip.trip_date between :from and :to
                union all
                select trip.assistant_staff_id, 'TRIP', trip.id, trip.trip_date, false, false
                  from trip where trip.status = 'COMPLETED'
                   and trip.assistant_staff_id in (:staffIds) and trip.trip_date between :from and :to
                union all
                select attempt.staff_id, 'FAILED_ORDER', attempt.order_id,
                       cast(attempt.attempted_at at time zone 'Asia/Ho_Chi_Minh' as date), false, false
                  from delivery_attempt attempt
                 where attempt.result = 'FAILED' and cast(attempt.fail_reason as text) in (:reasons)
                   and attempt.staff_id in (:staffIds)
                   and cast(attempt.attempted_at at time zone 'Asia/Ho_Chi_Minh' as date) between :from and :to
                order by staff_id, work_date, type, activity_id
                """;
        MapSqlParameterSource params = new MapSqlParameterSource("from", from).addValue("to", to)
                .addValue("staffIds", staffIds).addValue("reasons", STAFF_FAULT_REASONS);
        return jdbc.query(sql, params, (rs, n) -> new PayrollWorkActivity(rs.getLong("staff_id"),
                rs.getString("type"), rs.getLong("activity_id"), rs.getObject("work_date", LocalDate.class),
                rs.getBoolean("remote"), rs.getBoolean("late")));
    }

    /** Loads adjustment totals for all lines in one query. */
    public java.util.Map<Long, BigDecimal> adjustmentTotals(List<Long> lineIds) {
        if (lineIds.isEmpty()) return java.util.Map.of();
        return jdbc.query("select payroll_line_id, sum(amount) total from payroll_adjustment "
                        + "where payroll_line_id in (:lineIds) group by payroll_line_id",
                new MapSqlParameterSource("lineIds", lineIds), rs -> {
                    java.util.Map<Long, BigDecimal> totals = new java.util.HashMap<>();
                    while (rs.next()) totals.put(rs.getLong("payroll_line_id"), rs.getBigDecimal("total"));
                    return totals;
                });
    }

    /** Returns the sum of all adjustments of a payroll line, or zero if there are none. */
    public BigDecimal adjustmentTotal(Long payrollLineId) {
        MapSqlParameterSource params = new MapSqlParameterSource("id", payrollLineId);
        return jdbc.queryForObject(ADJUSTMENT_TOTAL_SQL, params, BigDecimal.class);
    }

    /** Work entered after its source payroll was frozen, for next-period compensation review. */
    public List<LatePayrollWork> lateRecordedWork() {
        String sql = """
                select source.id as source_period_id, line.staff_id, account.email as staff_email,
                       'ORDER' as activity_type, orders.id as activity_id,
                       cast(attempt.attempted_at at time zone 'Asia/Ho_Chi_Minh' as date) as work_date,
                       attempt.recorded_at
                  from payroll_period source
                  join payroll_line line on line.period_id = source.id
                  join staff_profile profile on profile.id = line.staff_id
                  join user_account account on account.id = profile.user_id
                  join delivery_attempt attempt on true
                  join shipment_order orders on orders.id = attempt.order_id
                 where source.status in ('CLOSED', 'PAID')
                   and source.closed_at is not null
                   and attempt.result = 'SUCCESS'
                   and orders.status = 'DELIVERED'
                   and coalesce(orders.delivered_by, attempt.staff_id) = line.staff_id
                   and attempt.recorded_at > source.closed_at
                   and cast(attempt.attempted_at at time zone 'Asia/Ho_Chi_Minh' as date)
                       between source.from_date and source.to_date
                union
                select source.id, line.staff_id, account.email,
                       'TRIP', trip.id, trip.trip_date, trip.created_at
                  from payroll_period source
                  join payroll_line line on line.period_id = source.id
                  join staff_profile profile on profile.id = line.staff_id
                  join user_account account on account.id = profile.user_id
                  join trip on (trip.primary_staff_id = line.staff_id or trip.assistant_staff_id = line.staff_id)
                 where source.status in ('CLOSED', 'PAID')
                   and source.closed_at is not null
                   and trip.status = 'COMPLETED'
                   and trip.created_at > source.closed_at
                   and trip.trip_date between source.from_date and source.to_date
                 order by source_period_id, staff_email, work_date
                """;
        return jdbc.query(sql, new MapSqlParameterSource(), (rs, n) -> new LatePayrollWork(
                rs.getLong("source_period_id"), rs.getLong("staff_id"), rs.getString("staff_email"),
                rs.getString("activity_type"), rs.getLong("activity_id"),
                rs.getObject("work_date", LocalDate.class), rs.getTimestamp("recorded_at").toInstant()));
    }

    private static MapSqlParameterSource params(Long staffId, LocalDate from, LocalDate to) {
        return new MapSqlParameterSource("staffId", staffId).addValue("from", from).addValue("to", to);
    }
}
