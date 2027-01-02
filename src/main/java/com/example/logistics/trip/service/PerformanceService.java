package com.example.logistics.trip.service;

import com.example.logistics.common.excel.ExcelSheets;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** DSP-D: hiệu suất xe và nhân sự của một bưu cục, không tính chuyến đã hủy. */
@Service
@RequiredArgsConstructor
public class PerformanceService {
    private final JdbcTemplate jdbc;

    public List<Map<String, Object>> staff(Long hubId, LocalDate from, LocalDate to) {
        return jdbc.queryForList("""
                SELECT s.full_name AS name, COUNT(t.id) AS trips,
                       COUNT(t.id) FILTER (WHERE t.status::text = 'COMPLETED') AS completed,
                       COALESCE(SUM((SELECT COUNT(*) FROM delivery_attempt a JOIN trip_shipment ts ON ts.id = a.trip_shipment_id
                           WHERE ts.trip_id = t.id AND a.result::text = 'SUCCESS')), 0) AS delivered,
                       COALESCE(SUM((SELECT COUNT(*) FROM delivery_attempt a JOIN trip_shipment ts ON ts.id = a.trip_shipment_id
                           WHERE ts.trip_id = t.id AND a.result::text = 'FAILED')), 0) AS failed
                FROM staff_profile s
                LEFT JOIN trip t ON (t.primary_staff_id = s.id OR t.assistant_staff_id = s.id)
                     AND t.hub_id = s.hub_id AND t.status::text <> 'CANCELLED' AND t.trip_date BETWEEN ? AND ?
                WHERE s.hub_id = ? AND s.staff_type::text IN ('DRIVER','DELIVERY')
                GROUP BY s.id, s.full_name ORDER BY completed DESC, trips DESC, name""", from, to, hubId);
    }

    public List<Map<String, Object>> vehicles(Long hubId, LocalDate from, LocalDate to) {
        return jdbc.queryForList("""
                SELECT v.plate_no AS name, COUNT(t.id) AS trips,
                       COUNT(t.id) FILTER (WHERE t.status::text = 'COMPLETED') AS completed,
                       COALESCE(SUM((SELECT COUNT(*) FROM trip_shipment ts WHERE ts.trip_id = t.id)), 0) AS orders,
                       COALESCE(SUM((SELECT COUNT(*) FROM incident i WHERE i.trip_id = t.id)), 0) AS incidents
                FROM vehicle v
                LEFT JOIN trip t ON t.vehicle_id = v.id AND t.hub_id = v.hub_id
                     AND t.status::text <> 'CANCELLED' AND t.trip_date BETWEEN ? AND ?
                WHERE v.hub_id = ?
                GROUP BY v.id, v.plate_no ORDER BY completed DESC, trips DESC, name""", from, to, hubId);
    }

    public byte[] excel(Long hubId, LocalDate from, LocalDate to) {
        return new ExcelSheets()
                .table("Staff", List.of("Staff", "Trips", "Completed", "Delivered", "Failed"),
                        rows(staff(hubId, from, to), "name", "trips", "completed", "delivered", "failed"))
                .table("Vehicles", List.of("Vehicle", "Trips", "Completed", "Orders", "Incidents"),
                        rows(vehicles(hubId, from, to), "name", "trips", "completed", "orders", "incidents"))
                .toBytes();
    }

    private List<Object[]> rows(List<Map<String, Object>> data, String... keys) {
        return data.stream().map(r -> java.util.Arrays.stream(keys).map(r::get).toArray()).toList();
    }
}