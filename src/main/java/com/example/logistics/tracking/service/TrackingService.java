package com.example.logistics.tracking.service;

import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.tracking.dto.TrackingView;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TrackingService {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ShipmentOrderRepository orders;

    public Optional<TrackingView> find(String code) {
        if (code == null || code.isBlank()) return Optional.empty();
        return orders.findByWaybillNo(code.trim().toUpperCase(Locale.ROOT))
                .filter(o -> o.getStatus() != OrderStatus.DRAFT) // đơn Nháp chưa gửi, không công khai
                .map(this::toView);
    }

    private TrackingView toView(ShipmentOrder o) {
        LocalDateTime updated = LocalDateTime.ofInstant(o.getUpdatedAt(), VN);
        String label = o.getStatus().getLabel();
        // shortcut: chưa có bảng sự kiện hành trình nên timeline chỉ có trạng thái hiện tại; đổi khi có bảng tracking_event
        List<TrackingView.Event> events = List.of(new TrackingView.Event(updated, label, area(o.getDeliveryWard())));
        return new TrackingView(o.getWaybillNo(), o.getStatus(), label,
                area(o.getPickupWard()), area(o.getDeliveryWard()),
                maskPhone(o.getRecipientPhone()), updated, events);
    }

    static String area(WardCatalog ward) {
        return ward.getName() + ", " + ward.getProvince().getName();
    }

    /** 0912345421 -> 09•• ••• 421 */
    static String maskPhone(String phone) {
        if (phone == null || phone.length() < 6) return "•••";
        return phone.substring(0, 2) + "•• ••• " + phone.substring(phone.length() - 3);
    }
}
