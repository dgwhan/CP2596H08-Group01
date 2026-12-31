package com.example.logistics.trip.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.order.service.OrderStatusService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.repository.ScanEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** EXE-2: quét nhập và xuất bưu cục. Lần quét cuối cho biết kiện đang ở đâu. */
@Service
@RequiredArgsConstructor
public class HubScanService {
    public static final Set<ScanType> HUB_SCANS = EnumSet.of(ScanType.HUB_IN, ScanType.HUB_OUT);
    private static final Set<OrderStatus> IN_NETWORK = EnumSet.of(OrderStatus.PICKED_UP, OrderStatus.IN_TRANSIT,
            OrderStatus.DELIVERY_FAILED, OrderStatus.RETURNING);

    private final TripService tripService;
    private final ShipmentOrderRepository orders;
    private final OrderStatusService orderStatus;
    private final ScanEventRepository scans;
    private final IncidentService incidents;

    /** Quét sai: báo lỗi cho nhân viên nhưng vẫn lưu cảnh báo cho DSP-4. */
    static class WrongScanException extends IllegalStateException {
        WrongScanException(String message) {
            super(message);
        }
    }

    @Transactional(noRollbackFor = WrongScanException.class)
    public void scan(String email, String code, ScanType type) {
        if (!HUB_SCANS.contains(type)) throw new IllegalArgumentException("Choose check in or check out.");
        StaffProfile me = tripService.staffOf(email);
        Hub hub = me.getHub();
        String waybillNo = Forms.required(code, 20, "Waybill number").toUpperCase(Locale.ROOT);
        ShipmentOrder o = orders.lockByWaybillNo(waybillNo)
                .orElseThrow(() -> wrong(null, me, "No order has waybill number " + waybillNo + "."));
        if (!IN_NETWORK.contains(o.getStatus())) {
            throw wrong(o, me, "Order " + o.getWaybillNo() + " is " + o.getStatus().getLabel().toLowerCase()
                    + " and cannot be scanned.");
        }
        ScanEvent last = scans.findFirstByOrderIdAndScanTypeInOrderByIdDesc(o.getId(), HUB_SCANS).orElse(null);
        Hub at = last != null && last.getScanType() == ScanType.HUB_IN ? last.getHub() : null; // null: đang trên đường
        if (type == ScanType.HUB_IN && at != null) {
            throw wrong(o, me, "Order " + o.getWaybillNo() + " is already checked in at " + at.getName() + ".");
        }
        if (type == ScanType.HUB_OUT) {
            if (at == null || !at.getId().equals(hub.getId())) {
                throw wrong(o, me, "Order " + o.getWaybillNo() + " is not checked in at your hub.");
            }
            if (orders.isInTrip(o.getId())) {
                throw new IllegalStateException("Order " + o.getWaybillNo()
                        + " is on a planned trip and is checked out when that trip starts.");
            }
        }

        ScanEvent e = new ScanEvent();
        e.setOrder(o);
        e.setHub(hub);
        e.setScannedBy(me);
        e.setScanType(type);
        e.setScanResult(ScanResult.SUCCESS);
        e.setScannedAt(Instant.now());
        scans.save(e);
        String note = (type == ScanType.HUB_IN ? "Arrived at " : "Left ") + hub.getName();
        if (o.getStatus() == OrderStatus.PICKED_UP) orderStatus.move(o, OrderStatus.IN_TRANSIT, me.getUser(), note);
        else orderStatus.addNote(o, me.getUser(), note);
    }

    private WrongScanException wrong(ShipmentOrder o, StaffProfile me, String message) {
        incidents.wrongScan(o, me, message);
        return new WrongScanException(message);
    }
}
