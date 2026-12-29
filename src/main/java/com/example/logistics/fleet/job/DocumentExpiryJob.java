package com.example.logistics.fleet.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class DocumentExpiryJob {
    private final JdbcTemplate jdbc;
    private final ObjectProvider<JavaMailSender> mail;

    /** Giấy tờ đã hết hạn hoặc sắp hết hạn của xe và tài xế còn khai thác. */
    private static final String ALERTS = """
            WITH docs AS (
                SELECT 'VEHICLE' AS ref_type, id AS ref_id, hub_id,
                       'Vehicle ' || plate_no || ': inspection' AS label, inspection_expiry AS expiry
                FROM vehicle WHERE status <> 'RETIRED'
                UNION ALL
                SELECT 'VEHICLE', id, hub_id, 'Vehicle ' || plate_no || ': insurance', insurance_expiry
                FROM vehicle WHERE status <> 'RETIRED'
                UNION ALL
                SELECT 'STAFF', id, hub_id, 'Driver ' || employee_code || ': license', license_expiry
                FROM staff_profile WHERE staff_type = 'DRIVER' AND status <> 'INACTIVE'
            ), alerts AS (
                SELECT ref_type, ref_id, hub_id, expiry < current_date AS expired, expiry,
                       label || CASE WHEN expiry < current_date THEN ' expired on ' ELSE ' expires on ' END
                             || to_char(expiry, 'YYYY-MM-DD') AS message
                FROM docs
                WHERE expiry <= current_date + COALESCE(
                    (SELECT CASE WHEN value ~ '^[0-9]+$' THEN value::int ELSE 30 END
                     FROM system_setting WHERE key = 'DOC_WARNING_DAYS'), 30)
            )
            """;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 0 6 * * *", zone = "Asia/Ho_Chi_Minh")
    public void notifyExpiringDocuments() {
        log.info("DocumentExpiryJob is running");
        // Chỉ những cảnh báo mới (chưa gửi cho người đó) mới được ghi và gửi mail.
        List<String[]> created = jdbc.query(ALERTS + """
                , ins AS (
                    INSERT INTO user_notification (id, user_id, type, ref_type, ref_id, message)
                    SELECT nextval('app_id_seq'), u.id, 'DOC_EXPIRY', a.ref_type, a.ref_id, a.message
                    FROM alerts a
                    JOIN user_account u ON u.status = 'ACTIVE'
                    JOIN role r ON r.id = u.role_id
                    WHERE (r.code = 'ADMIN'
                           OR (r.code = 'DISPATCHER' AND EXISTS (
                                 SELECT 1 FROM staff_profile s WHERE s.user_id = u.id AND s.hub_id = a.hub_id)))
                      AND NOT EXISTS (
                          SELECT 1 FROM user_notification n
                          WHERE n.user_id = u.id AND n.ref_type = a.ref_type
                            AND n.ref_id = a.ref_id AND n.message = a.message)
                    RETURNING user_id, message
                )
                SELECT u.email, ins.message FROM ins JOIN user_account u ON u.id = ins.user_id
                """, (rs, i) -> new String[]{rs.getString(1), rs.getString(2)});
        sendEmails(created);
    }

    private void sendEmails(List<String[]> created) {
        if (created.isEmpty()) return;
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null) {
            log.warn("Mail is not configured, {} document alerts were saved but not emailed", created.size());
            return;
        }
        Map<String, StringBuilder> byEmail = new LinkedHashMap<>();
        for (String[] row : created)
            byEmail.computeIfAbsent(row[0], k -> new StringBuilder()).append("- ").append(row[1]).append('\n');

        byEmail.forEach((email, lines) -> {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(email);
            message.setSubject("KARGO document expiry alert");
            message.setText("These documents are expired or expiring soon:\n" + lines);
            try {
                sender.send(message);
            } catch (MailException ex) {
                log.error("Could not email {}", email, ex);
            }
        });
    }

    public int warningDays() {
        List<Integer> vals = jdbc.query(
                "SELECT CASE WHEN value ~ '^[0-9]+$' THEN value::int ELSE 30 END FROM system_setting WHERE key = 'DOC_WARNING_DAYS'",
                (rs, i) -> rs.getInt(1));
        return vals.isEmpty() ? 30 : Math.max(0, vals.get(0));
    }

    public List<Map<String, Object>> alertsForHub(Long hubId) {
        return jdbc.queryForList(ALERTS + "SELECT message, expired FROM alerts WHERE hub_id = ? ORDER BY expiry", hubId);
    }

    /** Chuyến chưa chạy (DRAFT/ASSIGNED) có xe hoặc tài xế đã hết hạn giấy tờ: cảnh báo tái phân công. */
    public List<Map<String, Object>> tripReassignmentWarningsForHub(Long hubId) {
        return jdbc.queryForList("""
                SELECT DISTINCT t.trip_code, t.trip_date, t.status::text AS trip_status,
                       COALESCE(v.plate_no, sp.employee_code) AS resource_code
                FROM trip t
                LEFT JOIN vehicle v ON v.id = t.vehicle_id AND v.status <> 'RETIRED'
                  AND (v.inspection_expiry < current_date OR v.insurance_expiry < current_date)
                LEFT JOIN staff_profile sp ON (sp.id = t.primary_staff_id OR sp.id = t.assistant_staff_id)
                  AND sp.staff_type = 'DRIVER' AND sp.status <> 'INACTIVE'
                  AND sp.license_expiry < current_date
                WHERE t.hub_id = ? AND t.status IN ('DRAFT', 'ASSIGNED')
                  AND (v.id IS NOT NULL OR sp.id IS NOT NULL)
                ORDER BY t.trip_date NULLS LAST, t.trip_code""", hubId);
    }
}