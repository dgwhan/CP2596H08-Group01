package com.example.logistics.trip.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** DSP-4: tạo, phân loại, phân công sự cố trong phạm vi bưu cục của Dispatcher. */
@Service
@RequiredArgsConstructor
public class IncidentService {
    public static final List<String> TYPES = List.of("DELAYED", "WRONG_ROUTE", "LOST", "UNDELIVERABLE",
            "VEHICLE_BREAKDOWN", "OVERDUE", "HUB_STATIONARY", "DELIVERY_FAILED_3RD", "TRIP_OVERDUE", "WRONG_SCAN");
    public static final List<String> SEVERITIES = List.of("LOW", "MEDIUM", "HIGH", "CRITICAL");
    public static final List<String> ACTIONS = List.of("REASSIGN_TRIP", "CHANGE_DRIVER", "CHANGE_VEHICLE",
            "CHANGE_ROUTE", "REDELIVER", "RETURN", "PROGRESS_NOTE");
    // STAFF là lỗi chủ quan (ACC-2 phạt), các loại còn lại là khách quan.
    public static final List<String> FAULTS = List.of("STAFF", "CUSTOMER", "VEHICLE", "OPERATIONAL", "EXTERNAL", "OTHER");
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    // Bưu cục của đơn: lần quét cuối, nếu chưa quét thì chuyến gần nhất.
    private static final String ORDER_HUB = """
            COALESCE(
              (SELECT e.hub_id FROM scan_event e WHERE e.order_id = %s AND e.scan_result = 'SUCCESS'
               ORDER BY e.scanned_at DESC, e.id DESC LIMIT 1),
              (SELECT tr.hub_id FROM trip_shipment ts JOIN trip tr ON tr.id = ts.trip_id
               WHERE ts.order_id = %s ORDER BY tr.id DESC LIMIT 1))""";

    private static final String SELECT = """
            SELECT i.id, i.incident_no, i.incident_type, i.severity::text AS severity, i.status::text AS status,
                   i.description, i.assignee_id, i.root_cause, i.fault_kind::text AS fault_kind, s.full_name AS assignee, o.waybill_no, t.trip_code,
                   (SELECT h.name || ' (' || e.scan_type::text || ', ' ||
                           to_char(e.scanned_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'DD/MM/YYYY HH24:MI') || ')'
                    FROM scan_event e JOIN hub h ON h.id = e.hub_id
                    WHERE e.order_id = i.order_id AND e.scan_result = 'SUCCESS'
                    ORDER BY e.scanned_at DESC, e.id DESC LIMIT 1) AS last_scan,
                   (SELECT string_agg(r.trip_code, ', ') FROM trip r
                    WHERE r.status::text = 'IN_PROGRESS' AND (r.id = i.trip_id OR r.id IN
                          (SELECT ts.trip_id FROM trip_shipment ts WHERE ts.order_id = i.order_id))) AS running_trip,
                   to_char(i.due_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'DD/MM/YYYY HH24:MI') AS due,
                   to_char(i.due_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD"T"HH24:MI') AS due_input
            FROM incident i
            LEFT JOIN shipment_order o ON o.id = i.order_id
            LEFT JOIN trip t ON t.id = i.trip_id
            LEFT JOIN staff_profile s ON s.id = i.assignee_id
            WHERE COALESCE(t.hub_id, %s) = ?
            """.formatted(ORDER_HUB.formatted("i.order_id", "i.order_id"));

    private final JdbcTemplate jdbc;

    public Long hubOf(String email) {
        return jdbc.queryForObject("""
                SELECT s.hub_id FROM staff_profile s JOIN user_account u ON u.id = s.user_id
                WHERE lower(u.email) = lower(?)""", Long.class, email);
    }

    public List<Map<String, Object>> list(Long hubId, String status) {
        String filter = status == null || status.isBlank() ? "" : status;
        return jdbc.queryForList(SELECT + """
                 AND (? = '' OR i.status::text = ?)
                ORDER BY (i.status::text IN ('OPEN','IN_PROGRESS')) DESC, i.severity DESC, i.id DESC
                LIMIT 200""", hubId, filter, filter);
    }

    public long countOpen(Long hubId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM (" + SELECT
                + " AND i.status::text IN ('OPEN','IN_PROGRESS')) q", Long.class, hubId);
    }

    public Map<String, Object> find(Long hubId, Long id) {
        var rows = jdbc.queryForList(SELECT + " AND i.id = ?", hubId, id);
        if (rows.isEmpty()) throw new IllegalArgumentException("Incident not found.");
        return rows.get(0);
    }

    public List<Map<String, Object>> staff(Long hubId) {
        return jdbc.queryForList("""
                SELECT id, full_name, staff_type::text AS staff_type FROM staff_profile
                WHERE hub_id = ? AND status::text = 'ACTIVE' ORDER BY full_name""", hubId);
    }

    @Transactional
    public Long create(Long hubId, String email, String code, String type, String severity, String description) {
        check(type, severity);
        String c = code == null ? "" : code.trim().toUpperCase();
        String text = description == null ? "" : description.trim();
        if (text.isEmpty() || text.length() > 500) throw new IllegalArgumentException("Description is required (max 500).");

        var orders = jdbc.queryForList("SELECT o.id FROM shipment_order o WHERE upper(o.waybill_no) = ? AND "
                + ORDER_HUB.formatted("o.id", "o.id") + " = ?", c, hubId);
        var trips = jdbc.queryForList("SELECT id FROM trip WHERE upper(trip_code) = ? AND hub_id = ?", c, hubId);
        if (orders.isEmpty() && trips.isEmpty())
            throw new IllegalArgumentException("No waybill or trip with this code at your hub.");
        Object orderId = orders.isEmpty() ? null : orders.get(0).get("id");
        Object tripId = orders.isEmpty() ? trips.get(0).get("id") : null;

        Integer open = jdbc.queryForObject("""
                SELECT COUNT(*) FROM incident WHERE %s = ? AND incident_type = ?
                AND status::text IN ('OPEN','IN_PROGRESS')""".formatted(orderId != null ? "order_id" : "trip_id"),
                Integer.class, orderId != null ? orderId : tripId, type);
        if (open != null && open > 0) throw new IllegalArgumentException("An open incident of this type already exists.");

        Long id = jdbc.queryForObject("SELECT nextval('app_id_seq')", Long.class);
        jdbc.update("""
                INSERT INTO incident (id, order_id, trip_id, incident_no, incident_type, severity, status, description)
                VALUES (?, ?, ?, ?, ?, ?::incident_severity, 'OPEN'::incident_status, ?)""",
                id, orderId, tripId, "INC" + id, type, severity, text);
        record(email, id, "CREATE", "Incident created");
        return id;
    }

    /** Phân loại lại và (tùy chọn) phân công. Có người xử lý thì chuyển sang IN_PROGRESS. */
    @Transactional
    public void update(Long hubId, String email, Long id, String type, String severity, Long assigneeId, LocalDateTime dueAt) {
        check(type, severity);
        var current = find(hubId, id);
        if (!List.of("OPEN", "IN_PROGRESS").contains(current.get("status")))
            throw new IllegalStateException("This incident is already finished.");
        Object previous = current.get("assignee_id");

        if (assigneeId == null) {
            if (previous != null) throw new IllegalArgumentException("Choose an assignee.");
            jdbc.update("UPDATE incident SET incident_type = ?, severity = ?::incident_severity WHERE id = ?",
                    type, severity, id);
            record(email, id, "CLASSIFY", type + ", " + severity);
            return;
        }
        if (staff(hubId).stream().noneMatch(s -> assigneeId.equals(((Number) s.get("id")).longValue())))
            throw new IllegalArgumentException("The assignee must be active staff of your hub.");
        if (dueAt == null) throw new IllegalArgumentException("Set a deadline.");
        Instant due = dueAt.atZone(ZONE).toInstant();
        boolean unchanged = dueAt.toString().equals(current.get("due_input"));
        if (!unchanged && due.isBefore(Instant.now()))
            throw new IllegalArgumentException("The deadline must be in the future.");

        jdbc.update("""
                UPDATE incident SET incident_type = ?, severity = ?::incident_severity, assignee_id = ?,
                       due_at = ?, status = 'IN_PROGRESS'::incident_status WHERE id = ?""",
                type, severity, assigneeId, Timestamp.from(due), id);
        String name = staff(hubId).stream().filter(s -> assigneeId.equals(((Number) s.get("id")).longValue()))
                .map(s -> (String) s.get("full_name")).findFirst().orElse("");
        record(email, id, "ASSIGN", type + ", " + severity + ", " + name + ", deadline " + dueAt.toString().replace('T', ' '));

        if (previous == null || ((Number) previous).longValue() != assigneeId) {
            jdbc.update("""
                    INSERT INTO user_notification (id, user_id, type, ref_type, ref_id, message)
                    SELECT nextval('app_id_seq'), user_id, 'INCIDENT', 'INCIDENT', ?, ?
                    FROM staff_profile WHERE id = ? AND user_id IS NOT NULL""",
                    id, "Incident " + current.get("incident_no") + " was assigned to you.", assigneeId);
        }
    }

    public List<Map<String, Object>> history(Long id) {
        return jdbc.queryForList("""
                SELECT a.action_type, a.note, s.full_name,
                       to_char(a.performed_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'DD/MM/YYYY HH24:MI') AS at
                FROM incident_action a JOIN staff_profile s ON s.id = a.performed_by
                WHERE a.incident_id = ? ORDER BY a.performed_at, a.id""", id);
    }

    /** Ghi phương án hoặc tiến độ. Không tự đổi chuyến/xe: việc đó làm ở DSP-3. */
    @Transactional
    public void propose(Long hubId, String email, Long id, String action, String note) {
        requireOpen(find(hubId, id));
        if (!ACTIONS.contains(action)) throw new IllegalArgumentException("Invalid action.");
        record(email, id, action, required(note, "Note"));
    }

    @Transactional
    public void close(Long hubId, String email, Long id, String rootCause, String remedy,
                      String fault, boolean damage) {
        var current = find(hubId, id);
        requireOpen(current);
        if (!FAULTS.contains(fault)) throw new IllegalArgumentException("Choose whose fault it was.");
        String cause = required(rootCause, "Root cause");
        String fix = required(remedy, "Remedy");
        int rows = jdbc.update("""
                UPDATE incident SET status = 'CLOSED'::incident_status, root_cause = ?,
                       fault_kind = ?::fault_kind, closed_at = now()
                WHERE id = ? AND status::text IN ('OPEN','IN_PROGRESS')""", cause, fault, id);
        if (rows == 0) throw new IllegalStateException("This incident is already finished.");
        record(email, id, "CLOSE", fix);
        if (damage) {
            jdbc.update("""
                    INSERT INTO user_notification (id, user_id, type, ref_type, ref_id, message)
                    SELECT nextval('app_id_seq'), u.id, 'INCIDENT', 'INCIDENT', ?, ?
                    FROM user_account u JOIN role r ON r.id = u.role_id WHERE r.code = 'ADMIN'""",
                    id, "Incident " + current.get("incident_no") + " caused damage. A complaint may follow.");
        }
    }

    private void record(String email, Long id, String action, String note) {
        int rows = jdbc.update("""
                INSERT INTO incident_action (id, incident_id, performed_by, action_type, note, performed_at)
                SELECT nextval('app_id_seq'), ?, s.id, ?, ?, now()
                FROM staff_profile s JOIN user_account u ON u.id = s.user_id
                WHERE lower(u.email) = lower(?)""", id, action, note, email);
        if (rows != 1) throw new IllegalStateException("No staff profile is linked to this account.");
    }

    private void requireOpen(Map<String, Object> incident) {
        if (!List.of("OPEN", "IN_PROGRESS").contains(incident.get("status")))
            throw new IllegalStateException("This incident is already finished.");
    }

    private String required(String value, String label) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty() || v.length() > 255) throw new IllegalArgumentException(label + " is required (max 255).");
        return v;
    }

    private void check(String type, String severity) {
        if (!TYPES.contains(type) || !SEVERITIES.contains(severity))
            throw new IllegalArgumentException("Invalid type or severity.");
    }
}