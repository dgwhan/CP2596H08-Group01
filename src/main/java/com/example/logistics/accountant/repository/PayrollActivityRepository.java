package com.example.logistics.accountant.repository;

import com.example.logistics.accountant.service.PayrollCalculator.CompletedTrip;
import com.example.logistics.accountant.service.PayrollCalculator.DeliveredOrder;
import com.example.logistics.accountant.service.PayrollCalculator.FaultyFailure;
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
               and %s between :from and :to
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

    /** Returns the sum of all adjustments of a payroll line, or zero if there are none. */
    public BigDecimal adjustmentTotal(Long payrollLineId) {
        MapSqlParameterSource params = new MapSqlParameterSource("id", payrollLineId);
        return jdbc.queryForObject(ADJUSTMENT_TOTAL_SQL, params, BigDecimal.class);
    }

    private static MapSqlParameterSource params(Long staffId, LocalDate from, LocalDate to) {
        return new MapSqlParameterSource("staffId", staffId).addValue("from", from).addValue("to", to);
    }
}