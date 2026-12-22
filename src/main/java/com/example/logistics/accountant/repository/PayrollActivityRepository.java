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

@Repository
@RequiredArgsConstructor
public class PayrollActivityRepository {
    // Failure reasons that count as the staff member's fault.
    private static final List<String> STAFF_FAULT_REASONS = List.of("DAMAGED");
    private static final String LOCAL_DATE = "cast(a.attempted_at at time zone 'Asia/Ho_Chi_Minh' as date)";

    private final NamedParameterJdbcTemplate jdbc;

    public List<DeliveredOrder> deliveredOrders(Long staffId, LocalDate from, LocalDate to) {
        String sql = "select o.id, " + LOCAL_DATE + " as work_date, w.is_remote,"
                + " coalesce(a.attempted_at > o.promised_delivery_at, false) as late"
                + " from delivery_attempt a"
                + " join shipment_order o on o.id = a.order_id"
                + " join ward_catalog w on w.id = o.delivery_ward_id"
                + " where a.result = 'SUCCESS' and o.status = 'DELIVERED'"
                + " and coalesce(o.delivered_by, a.staff_id) = :staffId"
                + " and " + LOCAL_DATE + " between :from and :to"
                + " order by a.attempted_at";
        return jdbc.query(sql, params(staffId, from, to), (rs, n) -> new DeliveredOrder(rs.getLong("id"),
                rs.getObject("work_date", LocalDate.class), rs.getBoolean("is_remote"), rs.getBoolean("late")));
    }

    public List<CompletedTrip> completedTrips(Long staffId, LocalDate from, LocalDate to) {
        String sql = "select id, trip_date from trip where status = 'COMPLETED'"
                + " and (primary_staff_id = :staffId or assistant_staff_id = :staffId)"
                + " and trip_date between :from and :to order by trip_date, id";
        return jdbc.query(sql, params(staffId, from, to), (rs, n) ->
                new CompletedTrip(rs.getLong("id"), rs.getObject("trip_date", LocalDate.class)));
    }

    public List<FaultyFailure> faultyFailures(Long staffId, LocalDate from, LocalDate to) {
        String sql = "select a.order_id, " + LOCAL_DATE + " as work_date from delivery_attempt a"
                + " where a.result = 'FAILED' and a.staff_id = :staffId"
                + " and cast(a.fail_reason as text) in (:reasons)"
                + " and " + LOCAL_DATE + " between :from and :to order by a.attempted_at";
        return jdbc.query(sql, params(staffId, from, to).addValue("reasons", STAFF_FAULT_REASONS), (rs, n) ->
                new FaultyFailure(rs.getLong("order_id"), rs.getObject("work_date", LocalDate.class)));
    }

    /** Staff who delivered an order or completed a trip in the range, even if their account is now locked. */
    public List<Long> activeStaffIds(LocalDate from, LocalDate to) {
        String sql = "select coalesce(o.delivered_by, a.staff_id) from delivery_attempt a"
                + " join shipment_order o on o.id = a.order_id"
                + " where a.result = 'SUCCESS' and o.status = 'DELIVERED' and " + LOCAL_DATE + " between :from and :to"
                + " union select primary_staff_id from trip where status = 'COMPLETED'"
                + " and primary_staff_id is not null and trip_date between :from and :to"
                + " union select assistant_staff_id from trip where status = 'COMPLETED'"
                + " and assistant_staff_id is not null and trip_date between :from and :to";
        return jdbc.queryForList(sql, new MapSqlParameterSource("from", from).addValue("to", to), Long.class);
    }

    public BigDecimal adjustmentTotal(Long payrollLineId) {
        return jdbc.queryForObject("select coalesce(sum(amount), 0) from payroll_adjustment where payroll_line_id = :id",
                new MapSqlParameterSource("id", payrollLineId), BigDecimal.class);
    }

    private static MapSqlParameterSource params(Long staffId, LocalDate from, LocalDate to) {
        return new MapSqlParameterSource("staffId", staffId).addValue("from", from).addValue("to", to);
    }
}