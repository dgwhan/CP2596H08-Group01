package com.example.logistics.fleet.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AccountRequestService {
    private final JdbcTemplate jdbc;

    @Transactional
    public void request(Long staffId) {
        var rows = jdbc.queryForList("""
                SELECT employee_code, full_name, staff_type::text AS staff_type,
                       status::text AS status, user_id
                FROM staff_profile WHERE id = ? AND staff_type IN ('DRIVER', 'DELIVERY')""", staffId);
        if (rows.isEmpty()) throw new IllegalArgumentException("Staff profile not found.");
        var row = rows.get(0);
        if ("INACTIVE".equals(row.get("status")))
            throw new IllegalArgumentException("Cannot request an account for an inactive staff member.");
        if (row.get("user_id") != null) throw new IllegalArgumentException("This person already has an account.");
        if (requestedStaffIds().contains(staffId)) throw new IllegalArgumentException("An account request was already sent.");

        String type = "DRIVER".equals(row.get("staff_type")) ? "Driver" : "Courier";
        String message = "Dispatcher requests a login account for " + row.get("employee_code")
                + " " + row.get("full_name") + " (" + type + ")";
        if (message.length() > 255) message = message.substring(0, 255);

        int sent = jdbc.update("""
                INSERT INTO user_notification (id, user_id, type, ref_type, ref_id, message)
                SELECT nextval('app_id_seq'), u.id, 'ACCOUNT_REQUEST', 'STAFF', ?, ?
                FROM user_account u JOIN role r ON r.id = u.role_id
                WHERE r.code = 'ADMIN' AND u.status = 'ACTIVE'""", staffId, message);
        if (sent == 0) throw new IllegalArgumentException("No active admin to receive the request.");
    }

    public Set<Long> requestedStaffIds() {
        return new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT ref_id FROM user_notification
                WHERE type = 'ACCOUNT_REQUEST' AND ref_type = 'STAFF'""", Long.class));
    }
}