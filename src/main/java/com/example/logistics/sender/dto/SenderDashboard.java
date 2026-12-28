package com.example.logistics.sender.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Số liệu SND-D. Số đơn tính theo ngày tạo trong kỳ; {@code codToBePaid} là số dư hiện tại, không theo kỳ. */
public record SenderDashboard(LocalDate from, LocalDate to, long total, long pending, long inTransit,
                              long delivered, long failed, long inComplaint,
                              BigDecimal codToBePaid, BigDecimal codPaid, List<Point> points) {
    /** Một cột của biểu đồ số đơn: một ngày hoặc một tháng. */
    public record Point(String label, long count) {}

    public long max() {
        return points.stream().mapToLong(Point::count).max().orElse(0);
    }

    /** Tỷ lệ giao thành công trên các đơn đã có kết quả, làm tròn phần trăm. */
    public long successPct() {
        return finished() == 0 ? 0 : Math.round(100.0 * delivered / finished());
    }

    public long finished() {
        return delivered + failed;
    }
}
