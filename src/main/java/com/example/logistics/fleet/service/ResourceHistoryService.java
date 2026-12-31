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
        String normalized = "SHIPPER".equalsIgnoreCase(type.trim()) ? "DELIVERY" : type.trim().toUpperCase();
        return jdbc.queryForList(COLUMNS + " WHERE resource_type = ? ORDER BY id DESC LIMIT 200", normalized);
    }

    public Map<String, Object> statusSummary() {
        return jdbc.queryForMap("""
                SELECT
                  (SELECT count(*) FROM staff_profile WHERE staff_type = 'DRIVER'  AND status = 'ACTIVE') AS active_drivers,
                  (SELECT count(*) FROM staff_profile WHERE staff_type = 'DELIVERY' AND status = 'ACTIVE') AS active_shippers,
                  (SELECT count(*) FROM vehicle WHERE status = 'AVAILABLE') AS available_vehicles,
                  (SELECT count(*) FROM vehicle WHERE status = 'IN_USE') AS in_use_vehicles,
                  (SELECT count(*) FROM staff_profile WHERE staff_type = 'DRIVER'  AND status <> 'ACTIVE') AS unavailable_drivers,
                  (SELECT count(*) FROM staff_profile WHERE staff_type = 'DELIVERY' AND status <> 'ACTIVE') AS unavailable_shippers,
                  (SELECT count(*) FROM vehicle WHERE status IN ('MAINTENANCE','RETIRED')) AS unavailable_vehicles
                """);
    }

    public List<Map<String, Object>> staffUtilization() {
        return jdbc.queryForList("""
                SELECT sp.employee_code AS code, sp.full_name AS name, sp.staff_type::text AS type,
                       sp.status::text AS status, h.name AS hub_name,
                       COUNT(t.id) FILTER (WHERE t.status <> 'CANCELLED') AS total_trips,
                       COUNT(t.id) FILTER (WHERE t.status IN ('ASSIGNED', 'IN_PROGRESS')) AS active_trips,
                       COUNT(t.id) FILTER (WHERE t.status = 'COMPLETED') AS completed_trips
                FROM staff_profile sp
                JOIN hub h ON h.id = sp.hub_id
                LEFT JOIN trip t ON (t.primary_staff_id = sp.id OR t.assistant_staff_id = sp.id)
                WHERE sp.staff_type IN ('DRIVER', 'DELIVERY')
                GROUP BY sp.id, sp.employee_code, sp.full_name, sp.staff_type, sp.status, h.name
                ORDER BY sp.staff_type, sp.employee_code
                """);
    }

    public List<Map<String, Object>> vehicleUtilization() {
        return jdbc.queryForList("""
                SELECT v.plate_no AS code, v.vehicle_type AS name, v.required_license_class AS license_class,
                       v.status::text AS status, COALESCE(h.name, '-') AS hub_name,
                       COUNT(t.id) FILTER (WHERE t.status <> 'CANCELLED') AS total_trips,
                       COUNT(t.id) FILTER (WHERE t.status IN ('ASSIGNED', 'IN_PROGRESS')) AS active_trips,
                       COUNT(t.id) FILTER (WHERE t.status = 'COMPLETED') AS completed_trips
                FROM vehicle v
                LEFT JOIN hub h ON h.id = v.hub_id
                LEFT JOIN trip t ON t.vehicle_id = v.id
                GROUP BY v.id, v.plate_no, v.vehicle_type, v.required_license_class, v.status, h.name
                ORDER BY v.plate_no
                """);
    }
}