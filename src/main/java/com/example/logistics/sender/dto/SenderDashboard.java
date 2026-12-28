package com.example.logistics.sender.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Số liệu SND-D. Số đơn tính theo ngày tạo trong kỳ; {@code codToBePaid} là số dư hiện tại, không theo kỳ. */
public record SenderDashboard(LocalDate from, LocalDate to, long total, long draft, long pending, long confirmed,
                              long inTransit, long delivered, long failed, long stopped, long inComplaint,
                              BigDecimal codToBePaid, BigDecimal codPaid, List<Point> points) {
    /** Một cột của biểu đồ số đơn: một ngày hoặc một tháng. */
    public record Point(String label, long count) {}

    public record Stage(String label, long count) {}

    /** Đơn trong kỳ theo từng bước, cộng lại đúng bằng {@code total}. */
    public List<Stage> stages() {
        return List.of(new Stage("Draft", draft), new Stage("Waiting for confirmation", pending),
                new Stage("Waiting for pickup", confirmed), new Stage("In transit", inTransit),
                new Stage("Delivered", delivered), new Stage("Failed or returned", failed),
                new Stage("Cancelled or rejected", stopped));
    }

    /** Đỉnh trục tung: số chẵn tròn nhỏ nhất đủ chứa {@code max}, để vạch giữa luôn là số nguyên. */
    public long axisMax() {
        long unit = 1;
        while (max() > 10 * unit) unit *= 10;
        long step = 2 * unit;
        return Math.max(step, (max() + step - 1) / step * step);
    }

    /** Khoảng cách giữa các nhãn trục hoành, tối đa 5 nhãn. */
    public int labelStep() {
        return (points.size() + 4) / 5;
    }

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
