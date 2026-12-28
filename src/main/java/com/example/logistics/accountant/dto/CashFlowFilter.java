package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.ServiceType;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/** Bộ lọc báo cáo dòng tiền, mọi ô đều được bỏ trống. */
public record CashFlowFilter(String waybill, ServiceType service, OrderStatus orderStatus, CodStage stage,
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate pickupFrom,
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate pickupTo,
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate doneFrom,
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate doneTo) {
    private static final LocalDate MIN = LocalDate.of(1900, 1, 1), MAX = LocalDate.of(9999, 12, 31);

    /** Giá trị đưa vào SQL: không có null, vì Postgres không suy được kiểu của tham số null. */
    public record Bound(String waybill, String service, String orderStatus, String stage, LocalDate pickupFrom,
                        LocalDate pickupTo, boolean anyDone, LocalDate doneFrom, LocalDate doneTo) {}

    public Bound bound() {
        return new Bound(waybill == null ? "" : waybill.trim(), name(service), name(orderStatus), name(stage),
                pickupFrom == null ? MIN : pickupFrom, pickupTo == null ? MAX : pickupTo,
                doneFrom == null && doneTo == null, doneFrom == null ? MIN : doneFrom, doneTo == null ? MAX : doneTo);
    }

    private static String name(Enum<?> e) {
        return e == null ? "" : e.name();
    }
}
