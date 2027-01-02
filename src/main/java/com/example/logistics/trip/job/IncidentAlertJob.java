package com.example.logistics.trip.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/** DSP-4: quét định kỳ, tự tạo sự cố và báo Dispatcher của bưu cục liên quan. */
@Slf4j
@Component
@RequiredArgsConstructor
public class IncidentAlertJob {

    private final JdbcTemplate jdbc;

    private record Alert(
            Long orderId,
            Long tripId,
            Long hubId,
            String waybillNo,
            String type,
            String severity,
            String description,
            Instant dueAt,
            Instant occurredAt // mốc phát sinh vấn đề, dùng để không tạo trùng
    ) {}

    private static final String OVERDUE_SQL = """
            SELECT o.id AS order_id,
                   t.trip_id,
                   COALESCE(s.hub_id, t.hub_id) AS hub_id,
                   o.waybill_no,
                   'OVERDUE' AS incident_type,
                   'HIGH' AS severity,
                   'Shipment ' || o.waybill_no || ' is overdue.' AS description,
                   o.promised_delivery_at AS due_at,
                   o.promised_delivery_at AS occurred_at
            FROM shipment_order o
            LEFT JOIN LATERAL (
                SELECT se.hub_id
                FROM scan_event se
                WHERE se.order_id = o.id
                ORDER BY se.scanned_at DESC, se.id DESC
                LIMIT 1
            ) s ON true
            LEFT JOIN LATERAL (
                SELECT tr.id AS trip_id, tr.hub_id
                FROM trip_shipment ts
                JOIN trip tr ON tr.id = ts.trip_id
                WHERE ts.order_id = o.id
                  AND tr.status <> 'CANCELLED'
                ORDER BY tr.id DESC
                LIMIT 1
            ) t ON true
            WHERE o.promised_delivery_at < now()
              AND o.status IN (
                  'PICKED_UP', 'IN_TRANSIT',
                  'OUT_FOR_DELIVERY', 'DELIVERY_FAILED', 'RETURNING'
              )
              AND COALESCE(s.hub_id, t.hub_id) IS NOT NULL
            """;

    private static final String STATIONARY_SQL = """
            SELECT o.id AS order_id,
                   NULL::bigint AS trip_id,
                   se.hub_id,
                   o.waybill_no,
                   'HUB_STATIONARY' AS incident_type,
                   'MEDIUM' AS severity,
                   'Shipment ' || o.waybill_no || ' has stayed at hub '
                       || h.name || ' for too long.' AS description,
                   NULL::timestamptz AS due_at,
                   se.scanned_at AS occurred_at
            FROM shipment_order o
            JOIN LATERAL (
                SELECT e.hub_id, e.scan_type, e.scanned_at
                FROM scan_event e
                WHERE e.order_id = o.id
                  AND e.scan_type IN ('HUB_IN', 'HUB_OUT')
                ORDER BY e.scanned_at DESC, e.id DESC
                LIMIT 1
            ) se ON true
            JOIN hub h ON h.id = se.hub_id
            WHERE se.scan_type = 'HUB_IN'
              AND se.scanned_at < now() - (
                  COALESCE((
                      SELECT CASE
                          WHEN value ~ '^[0-9]+$' THEN value::int
                          ELSE 6
                      END
                      FROM system_setting
                      WHERE key = 'HUB_STATIONARY_HOURS'
                  ), 6) * interval '1 hour'
              )
              AND o.status IN ('PICKED_UP', 'IN_TRANSIT', 'DELIVERY_FAILED')
            """;

    private static final String THIRD_FAILURE_SQL = """
            SELECT o.id AS order_id,
                   latest.trip_id,
                   latest.hub_id,
                   o.waybill_no,
                   'DELIVERY_FAILED_3RD' AS incident_type,
                   'HIGH' AS severity,
                   'Shipment ' || o.waybill_no
                       || ' failed delivery three times and is returning.' AS description,
                   NULL::timestamptz AS due_at,
                   latest.attempted_at AS occurred_at
            FROM shipment_order o
            JOIN LATERAL (
                SELECT da.attempted_at, tr.id AS trip_id, tr.hub_id
                FROM delivery_attempt da
                JOIN trip_shipment ts ON ts.id = da.trip_shipment_id
                JOIN trip tr ON tr.id = ts.trip_id
                WHERE da.order_id = o.id
                ORDER BY da.attempted_at DESC, da.id DESC
                LIMIT 1
            ) latest ON true
            WHERE o.failed_attempts >= 3
              AND o.status = 'RETURNING'
            """;

    // Chuyến đã giao việc/đang chạy mà qua ngày vẫn chưa xong; ca đêm được kéo sang ngày hôm sau.
    private static final String TRIP_OVERDUE_SQL = """
            SELECT NULL::bigint AS order_id,
                   t.id AS trip_id,
                   t.hub_id,
                   t.trip_code AS waybill_no,
                   'TRIP_OVERDUE' AS incident_type,
                   'MEDIUM' AS severity,
                   'Trip ' || COALESCE(t.trip_code, t.id::text) || ' is past its shift and not completed.' AS description,
                   NULL::timestamptz AS due_at,
                   ((t.trip_date + CASE WHEN t.shift_code = 'NIGHT' THEN 2 ELSE 1 END)::timestamp
                       AT TIME ZONE 'Asia/Ho_Chi_Minh') AS occurred_at
            FROM trip t
            WHERE t.status IN ('ASSIGNED', 'IN_PROGRESS')
              AND t.hub_id IS NOT NULL
              AND t.trip_date + CASE WHEN t.shift_code = 'NIGHT' THEN 1 ELSE 0 END
                  < (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date
            """;

    @Transactional
    @Scheduled(fixedDelay = 300000, initialDelay = 30000)
    public void detectIncidents() {
        log.info("IncidentAlertJob is running");

        int created = 0;
        created += process(OVERDUE_SQL);
        created += process(STATIONARY_SQL);
        created += process(THIRD_FAILURE_SQL);
        created += process(TRIP_OVERDUE_SQL);

        log.info("IncidentAlertJob created {} incidents", created);
    }

    private int process(String sql) {
        List<Alert> alerts = jdbc.query(sql, (rs, row) -> {
            Timestamp due = rs.getTimestamp("due_at");

            long tripValue = rs.getLong("trip_id");
            Long tripId = rs.wasNull() ? null : tripValue;

            long hubValue = rs.getLong("hub_id");
            Long hubId = rs.wasNull() ? null : hubValue;

            long orderValue = rs.getLong("order_id");
            Long orderId = rs.wasNull() ? null : orderValue;

            return new Alert(
                    orderId,
                    tripId,
                    hubId,
                    rs.getString("waybill_no"),
                    rs.getString("incident_type"),
                    rs.getString("severity"),
                    rs.getString("description"),
                    due == null ? null : due.toInstant(),
                    rs.getTimestamp("occurred_at").toInstant()
            );
        });

        int created = 0;

        for (Alert alert : alerts) {
            if (createIncident(alert)) {
                created++;
            }
        }

        return created;
    }

    private boolean createIncident(Alert alert) {
        // Bỏ qua nếu sự cố cùng loại còn đang mở, hoặc đã đóng sau khi vấn đề này phát sinh.
        // Đơn kẹt lại lần nữa (mốc mới hơn) thì vẫn được cảnh báo.
        String target = alert.orderId() != null ? "order_id" : "trip_id";
        Integer exists = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM incident
                WHERE %s = ?
                  AND incident_type = ?
                  AND (closed_at IS NULL OR closed_at >= ?)
                """.formatted(target), Integer.class,
                alert.orderId() != null ? alert.orderId() : alert.tripId(),
                alert.type(),
                Timestamp.from(alert.occurredAt()));

        if (exists != null && exists > 0) {
            return false;
        }

        Long id = jdbc.queryForObject(
                "SELECT nextval('app_id_seq')", Long.class
        );

        if (id == null) {
            return false;
        }

        String incidentNo = "INC" + String.format("%017d", id);

        jdbc.update("""
                INSERT INTO incident (
                    id, order_id, trip_id, incident_no,
                    incident_type, severity, status,
                    description, due_at
                )
                VALUES (?, ?, ?, ?, ?,
                        ?::incident_severity,
                        'OPEN'::incident_status,
                        ?, ?)
                """,
                id,
                alert.orderId(),
                alert.tripId(),
                incidentNo,
                alert.type(),
                alert.severity(),
                alert.description(),
                alert.dueAt() == null ? null : Timestamp.from(alert.dueAt())
        );

        jdbc.update("""
                INSERT INTO user_notification (
                    id, user_id, type, ref_type, ref_id, message
                )
                SELECT nextval('app_id_seq'),
                       u.id,
                       'INCIDENT',
                       'INCIDENT',
                       ?,
                       ?
                FROM user_account u
                JOIN role r ON r.id = u.role_id
                JOIN staff_profile s ON s.user_id = u.id
                WHERE r.code = 'DISPATCHER'
                  AND u.status = 'ACTIVE'
                  AND s.status = 'ACTIVE'
                  AND s.hub_id = ?
                """,
                id,
                alert.description(),
                alert.hubId()
        );

        log.info("Created incident {} for {}", incidentNo, alert.waybillNo());
        return true;
    }
}