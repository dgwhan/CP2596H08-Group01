package com.example.logistics.fleet.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ResourceHistoryService {
    private final JdbcTemplate jdbc;

    private static final String COLUMNS = """
            SELECT resource_type, resource_code, resource_name, old_status, new_status, reason, changed_by,
                   to_char(changed_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD HH24:MI') AS changed_at
            FROM resource_status_history
            """;

    /** Ghi lại mỗi lần tạo hồ sơ hoặc đổi trạng thái của nhân sự, phương tiện. */
    public void record(String resourceType, Long resourceId, String resourceCode,
                       String resourceName, String oldStatus, String newStatus, String reason) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String changedBy = auth == null ? "system" : auth.getName();
        jdbc.update("""
                INSERT INTO resource_status_history
                    (resource_type, resource_id, resource_code, resource_name,
                     old_status, new_status, reason, changed_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, resourceType, resourceId, resourceCode, resourceName,
                oldStatus, newStatus, reason, changedBy);
    }

    public List<Map<String, Object>> findHistory(String type) {
        if (type == null || type.isBlank() || "ALL".equalsIgnoreCase(type)) {
            return jdbc.queryForList(COLUMNS + " ORDER BY id DESC LIMIT 200");
        }
        return jdbc.queryForList(COLUMNS + " WHERE resource_type = ? ORDER BY id DESC LIMIT 200", type.toUpperCase());
    }

    public Map<String, Object> statusSummary() {
        return jdbc.queryForMap("""
                SELECT
                  (SELECT count(*) FROM staff_profile WHERE staff_type = 'DRIVER'  AND status = 'ACTIVE') AS active_drivers,
                  (SELECT count(*) FROM staff_profile WHERE staff_type = 'DELIVERY' AND status = 'ACTIVE') AS active_shippers,
                  (SELECT count(*) FROM vehicle WHERE status = 'AVAILABLE') AS available_vehicles,
                  (SELECT count(*) FROM staff_profile WHERE staff_type = 'DRIVER'  AND status <> 'ACTIVE') AS unavailable_drivers,
                  (SELECT count(*) FROM staff_profile WHERE staff_type = 'DELIVERY' AND status <> 'ACTIVE') AS unavailable_shippers,
                  (SELECT count(*) FROM vehicle WHERE status IN ('MAINTENANCE','RETIRED')) AS unavailable_vehicles
                """);
    }
}