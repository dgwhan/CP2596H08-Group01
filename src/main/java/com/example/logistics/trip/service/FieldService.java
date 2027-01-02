package com.example.logistics.trip.service;

import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.fleet.service.ResourceHistoryService;
import com.example.logistics.order.service.OrderStatusService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

/** EXE-1, EXE-3, EXE-4: người đi chuyến lấy hàng, giao hàng, thu COD và trả hàng hoàn. */
@Service
@RequiredArgsConstructor
public class FieldService {
    /** Lấy hụt đủ số lần này thì hủy đơn, giao hụt đủ số lần này thì hoàn hàng. */
    public static final int MAX_ATTEMPTS = 3;

    private final TripService tripService;
    private final TripRepository trips;
    private final TripShipmentRepository stops;
    private final ShipmentOrderRepository orders;
    private final OrderStatusService orderStatus;
    private final ScanEventRepository scans;
    private final DeliveryAttemptRepository attempts;
    private final DeliveryProofRepository proofs;
    private final CodCollectionRepository cods;
    private final DocumentStore documents;
    private final ResourceHistoryService resourceHistory;
    private final IncidentService incidents;

    private record Visit(StaffProfile staff, TripShipment stop, ShipmentOrder order) {}

    /** Bắt đầu chuyến. Chuyến giao thì mọi kiện rời bưu cục và chuyển sang Đang giao. */
    @Transactional
    public void start(String email, Long tripId) {
        StaffProfile me = tripService.staffOf(email);
        Trip trip = lockMine(me, tripId);
        if (trip.getStatus() != TripStatus.ASSIGNED) throw new IllegalStateException("This trip has already started.");
        if (trip.getTripDate().isAfter(LocalDate.now())) {
            throw new IllegalStateException("This trip is planned for a later date.");
        }
        if (trip.getTripType() == TripType.DELIVERY) {
            tripService.checkRedeliveryDate(stops.findByTripIdOrderByStopSeq(tripId).stream()
                    .map(TripShipment::getOrder).toList(), LocalDate.now());
        }
        Vehicle vehicle = trips.lockVehicle(trip.getVehicle().getId()).orElseThrow();
        if (vehicle.getStatus() != VehicleStatus.AVAILABLE) {
            throw new IllegalStateException("Vehicle " + vehicle.getPlateNo() + " is not available. Contact your dispatcher.");
        }
        setVehicle(vehicle, VehicleStatus.IN_USE, trip);
        trip.setStatus(TripStatus.IN_PROGRESS);
        if (trip.getTripType() != TripType.DELIVERY) return;
        for (TripShipment stop : stops.findByTripIdOrderByStopSeq(tripId)) {
            ShipmentOrder o = orders.lockByWaybillNo(stop.getOrder().getWaybillNo()).orElseThrow();
            scan(o, trip, me, ScanType.HUB_OUT, ScanResult.SUCCESS);
            if (o.getStatus() == OrderStatus.RETURNING) orderStatus.addNote(o, me.getUser(), "On the way back to the sender");
            else orderStatus.move(o, OrderStatus.OUT_FOR_DELIVERY, me.getUser(), null);
        }
    }

    /** Mọi kiện của một đơn in cùng mã QR, nên quét một mã rồi đếm đủ số kiện. */
    @Transactional
    public void pickedUp(String email, Long tripId, Long stopId, String code, int packages) {
        Visit v = visit(email, tripId, stopId, OrderStatus.CONFIRMED);
        String waybillNo = v.order().getWaybillNo();
        if (!waybillNo.equals(code.trim().toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("The scanned code does not match order " + waybillNo + ".");
        }
        if (packages != v.order().getPackageCount()) {
            throw new IllegalArgumentException("Order " + waybillNo + " has " + v.order().getPackageCount()
                    + " packages, not " + packages + ". Count again, or record a failed pickup.");
        }
        String note = v.order().isPickupLate() ? "Picked up later than the scheduled time" : null;
        scan(v.order(), v.stop().getTrip(), v.staff(), ScanType.PICKUP, ScanResult.SUCCESS);
        orderStatus.move(v.order(), OrderStatus.PICKED_UP, v.staff().getUser(), note);
        finish(v.stop(), TripStopStatus.COMPLETED);
    }

    /** Lấy hụt lần 1-2: đơn quay lại danh sách chờ lấy. Lần 3: hủy đơn. */
    @Transactional
    public void pickupFailed(String email, Long tripId, Long stopId, String reason) {
        String why = Forms.required(reason, 150, "Reason");
        Visit v = visit(email, tripId, stopId, OrderStatus.CONFIRMED);
        scan(v.order(), v.stop().getTrip(), v.staff(), ScanType.PICKUP, ScanResult.FAILED);
        int failed = scans.countByOrderIdAndScanTypeAndScanResult(v.order().getId(), ScanType.PICKUP, ScanResult.FAILED);
        String note = "Pickup attempt " + failed + " of " + MAX_ATTEMPTS + " failed: " + why;
        if (failed >= MAX_ATTEMPTS) {
            orderStatus.move(v.order(), OrderStatus.CANCELLED, v.staff().getUser(), note + ". The order was cancelled.");
        } else {
            orderStatus.addNote(v.order(), v.staff().getUser(), note);
        }
        incidents.onTrip("PICKUP_FAILED", IncidentSeverity.MEDIUM, v.order(), v.stop().getTrip(), note);
        finish(v.stop(), TripStopStatus.SKIPPED);
    }

    /** {@code collected}: tiền COD thực thu, bắt buộc khi đơn có COD. Tọa độ có thể null khi máy không định vị được. */
    @Transactional
    public void delivered(String email, Long tripId, Long stopId, BigDecimal collected, MultipartFile photo,
                          BigDecimal lat, BigDecimal lng) {
        Visit v = visit(email, tripId, stopId, OrderStatus.OUT_FOR_DELIVERY);
        ShipmentOrder o = v.order();
        boolean hasCod = o.getCodAmount().signum() > 0;
        if (hasCod && (collected == null || collected.signum() < 0 || collected.stripTrailingZeros().scale() > 0
                || collected.precision() > 12)) {
            throw new IllegalArgumentException("Enter the COD you collected as a whole number in VND.");
        }
        if (photo == null || photo.isEmpty()) throw new IllegalArgumentException("Attach a delivery photo.");

        Instant now = Instant.now();
        proof(attempt(v, AttemptResult.SUCCESS, null, null, now), photo, lat, lng);
        if (hasCod) {
            CodCollection c = new CodCollection();
            c.setOrder(o);
            c.setStaff(v.staff());
            c.setExpectedAmount(o.getCodAmount());
            c.setCollectedAmount(collected);
            c.setDiffAmount(collected.subtract(o.getCodAmount()));
            c.setStatus(CodStatus.PENDING);
            c.setCollectedAt(now);
            cods.save(c);
        }
        o.setDeliveredBy(v.staff());
        orderStatus.move(o, OrderStatus.DELIVERED, v.staff().getUser(), null);
        finish(v.stop(), TripStopStatus.COMPLETED);
    }

    /** Giao hụt lần 1-2: chờ giao lại. Lần 3: hoàn hàng. Ảnh không bắt buộc. */
    @Transactional
    public void deliveryFailed(String email, Long tripId, Long stopId, FailReason reason, String note,
                               MultipartFile photo, BigDecimal lat, BigDecimal lng) {
        if (reason == null) throw new IllegalArgumentException("Choose a failure reason.");
        String detail = note == null || note.isBlank() ? null : Forms.required(note, 150, "Note");
        if (reason == FailReason.OTHER && detail == null) throw new IllegalArgumentException("Describe the reason.");
        Visit v = visit(email, tripId, stopId, OrderStatus.OUT_FOR_DELIVERY);
        ShipmentOrder o = v.order();
        DeliveryAttempt attempt = attempt(v, AttemptResult.FAILED, reason, detail, Instant.now());
        if (photo != null && !photo.isEmpty()) proof(attempt, photo, lat, lng);
        o.setFailedAttempts((short) (o.getFailedAttempts() + 1));
        boolean last = o.getFailedAttempts() >= MAX_ATTEMPTS;
        String history = "Delivery attempt " + o.getFailedAttempts() + " of " + MAX_ATTEMPTS + " failed: "
                + reason.name().toLowerCase().replace('_', ' ') + (detail == null ? "" : ", " + detail);
        orderStatus.move(o, last ? OrderStatus.RETURNING : OrderStatus.DELIVERY_FAILED, v.staff().getUser(), history);
        if (last) incidents.onTrip("DELIVERY_FAILED", IncidentSeverity.HIGH, o, v.stop().getTrip(), history);
        finish(v.stop(), TripStopStatus.SKIPPED);
    }

    @Transactional
    public void returned(String email, Long tripId, Long stopId) {
        Visit v = visit(email, tripId, stopId, OrderStatus.RETURNING);
        orderStatus.move(v.order(), OrderStatus.RETURNED, v.staff().getUser(), null);
        finish(v.stop(), TripStopStatus.COMPLETED);
    }

    /** Sender chưa nhận lại được: đơn vẫn Đang hoàn, chờ chuyến khác. */
    @Transactional
    public void returnFailed(String email, Long tripId, Long stopId, String reason) {
        String why = Forms.required(reason, 150, "Reason");
        Visit v = visit(email, tripId, stopId, OrderStatus.RETURNING);
        orderStatus.addNote(v.order(), v.staff().getUser(), "Return to sender failed: " + why);
        finish(v.stop(), TripStopStatus.SKIPPED);
    }

    private Trip lockMine(StaffProfile me, Long tripId) {
        return trips.lockById(tripId).filter(t -> t.getStatus() != TripStatus.CANCELLED && t.hasCrew(me))
                .orElseThrow(() -> new IllegalArgumentException("Trip not found."));
    }

    // khóa chuyến rồi đơn: bấm hai lần không ghi trùng
    private Visit visit(String email, Long tripId, Long stopId, OrderStatus expected) {
        StaffProfile me = tripService.staffOf(email);
        Trip trip = lockMine(me, tripId);
        if (trip.getStatus() != TripStatus.IN_PROGRESS) throw new IllegalStateException("Start the trip first.");
        TripShipment stop = stops.findById(stopId).filter(s -> s.getTrip().getId().equals(tripId))
                .orElseThrow(() -> new IllegalArgumentException("Stop not found."));
        if (stop.getStopStatus() != TripStopStatus.PENDING) throw new IllegalStateException("This stop is already done.");
        ShipmentOrder o = orders.lockByWaybillNo(stop.getOrder().getWaybillNo()).orElseThrow();
        if (o.getStatus() != expected) {
            throw new IllegalStateException("Order " + o.getWaybillNo() + " is " + o.getStatus().getLabel().toLowerCase() + ".");
        }
        return new Visit(me, stop, o);
    }

    private void finish(TripShipment stop, TripStopStatus result) {
        stop.setStopStatus(result);
        Trip trip = stop.getTrip();
        if (stops.existsByTripIdAndStopStatus(trip.getId(), TripStopStatus.PENDING)) return;
        trip.setStatus(TripStatus.COMPLETED);
        Vehicle vehicle = trips.lockVehicle(trip.getVehicle().getId()).orElseThrow();
        // Dispatcher có thể đã chuyển xe sang bảo trì giữa chuyến
        if (vehicle.getStatus() == VehicleStatus.IN_USE) setVehicle(vehicle, VehicleStatus.AVAILABLE, trip);
    }

    private void setVehicle(Vehicle v, VehicleStatus to, Trip trip) {
        resourceHistory.record("VEHICLE", v.getId(), v.getPlateNo(), v.getVehicleType(),
                v.getStatus().name(), to.name(), "Trip " + trip.getTripCode());
        v.setStatus(to);
    }

    private DeliveryAttempt attempt(Visit v, AttemptResult result, FailReason reason, String note, Instant at) {
        DeliveryAttempt a = new DeliveryAttempt();
        a.setOrder(v.order());
        a.setTripShipment(v.stop());
        a.setStaff(v.staff());
        a.setAttemptNo((short) (v.order().getFailedAttempts() + 1));
        a.setResult(result);
        a.setFailReason(reason);
        a.setNote(note);
        a.setAttemptedAt(at);
        return attempts.save(a);
    }

    private void proof(DeliveryAttempt attempt, MultipartFile photo, BigDecimal lat, BigDecimal lng) {
        String name = photo.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpg|jpeg)")) {
            throw new IllegalArgumentException("Attach a PNG or JPG delivery photo.");
        }
        DeliveryProof p = new DeliveryProof();
        p.setAttempt(attempt);
        p.setProofType("PHOTO");
        p.setFileUrl(documents.save(photo));
        p.setTakenAt(attempt.getAttemptedAt());
        if (within(lat, 90) && within(lng, 180)) {
            p.setLat(lat);
            p.setLng(lng);
        }
        proofs.save(p);
    }

    private static boolean within(BigDecimal degrees, int limit) {
        return degrees != null && degrees.abs().compareTo(BigDecimal.valueOf(limit)) <= 0;
    }

    private void scan(ShipmentOrder o, Trip trip, StaffProfile by, ScanType type, ScanResult result) {
        ScanEvent e = new ScanEvent();
        e.setOrder(o);
        e.setHub(trip.getHub());
        e.setTrip(trip);
        e.setScannedBy(by);
        e.setScanType(type);
        e.setScanResult(result);
        e.setScannedAt(Instant.now());
        scans.save(e);
    }
}
