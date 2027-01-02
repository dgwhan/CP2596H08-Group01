package com.example.logistics.trip.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** DSP-4: quét sai ở EXE-2 thì tạo sự cố và báo Dispatcher của bưu cục đang quét. */
@Service
@RequiredArgsConstructor
public class ScanAlertService {
    private final JdbcTemplate jdbc;

    @Transactional
    public void report(String email, String code, String scanType, String reason) {
        Long hubId = jdbc.queryForObject("""
                SELECT s.hub_id FROM staff_profile s JOIN user_account u ON u.id = s.user_id
                WHERE lower(u.email) = lower(?)""", Long.class, email);
        String waybill = code.trim().toUpperCase(Locale.ROOT);
        String text = (scanType + " " + waybill + ": " + reason);
        String description = text.substring(0, Math.min(text.length(), 500));

        var orders = jdbc.queryForList("SELECT id FROM shipment_order WHERE upper(waybill_no) = ?", waybill);
        Long incidentId = null;
        if (!orders.isEmpty()) {
            Object orderId = orders.get(0).get("id");
            Integer open = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM incident WHERE order_id = ? AND incident_type = 'WRONG_SCAN'
                    AND status::text IN ('OPEN','IN_PROGRESS')""", Integer.class, orderId);
            if (open != null && open > 0) return;
            incidentId = jdbc.queryForObject("SELECT nextval('app_id_seq')", Long.class);
            jdbc.update("""
                    INSERT INTO incident (id, order_id, incident_no, incident_type, severity, status, description)
                    VALUES (?, ?, ?, 'WRONG_SCAN', 'MEDIUM'::incident_severity, 'OPEN'::incident_status, ?)""",
                    incidentId, orderId, "INC" + incidentId, description);
        }
        // Mã không tồn tại thì không có đơn để gắn sự cố, chỉ gửi thông báo.
        String message = "Wrong scan. " + description;
        jdbc.update("""
                INSERT INTO user_notification (id, user_id, type, ref_type, ref_id, message)
                SELECT nextval('app_id_seq'), u.id, 'INCIDENT', 'INCIDENT', ?::bigint, ?
                FROM staff_profile s JOIN user_account u ON u.id = s.user_id JOIN role r ON r.id = u.role_id
                WHERE s.hub_id = ? AND r.code = 'DISPATCHER'""",
                incidentId, message.substring(0, Math.min(message.length(), 255)), hubId);
    }
}