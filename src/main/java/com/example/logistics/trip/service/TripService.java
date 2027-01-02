package com.example.logistics.trip.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.pricing.repository.NetworkVersionRepository;
import com.example.logistics.order.repository.OrderChangeRequestRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.repository.TripRepository;
import com.example.logistics.trip.repository.TripShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Stream;

/** DSP-3: Dispatcher gom đơn thành chuyến và phân công, trong phạm vi bưu cục của mình. */
@Service
@RequiredArgsConstructor
public class TripService {
    public static final List<String> SHIFTS = List.of("MORNING", "AFTERNOON", "NIGHT"); // cùng mã ca với DSP-2
    private static final List<StaffType> CREW = List.of(StaffType.DRIVER, StaffType.DELIVERY);

    private final TripRepository trips;
    private final TripShipmentRepository stops;
    private final ShipmentOrderRepository orders;
    private final DriverRepository staff;
    private final NetworkVersionRepository networks;
    private final OrderChangeRequestRepository changes;

    /** Ngày giao lại mới nhất chỉ áp dụng đến khi có lần giao tiếp theo. */
    public void checkRedeliveryDate(List<ShipmentOrder> selected, LocalDate tripDate) {
        List<Long> ids = selected.stream()
                .filter(o -> o.getStatus() == OrderStatus.DELIVERY_FAILED)
                .map(ShipmentOrder::getId).toList();
        if (ids.isEmpty()) return;
        Map<Long, LocalDate> earliest = new HashMap<>();
        for (OrderChangeRequest request : changes.redeliveries(ids)) {
            Object from = request.getChangeDetail() == null ? null : request.getChangeDetail().get("from");
            if (from != null) {
                earliest.put(request.getOrder().getId(),
                        LocalDate.parse(from.toString(), DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            }
        }
        for (ShipmentOrder order : selected) {
            LocalDate from = earliest.get(order.getId());
            if (from != null && tripDate.isBefore(from)) {
                throw new IllegalArgumentException("Order " + order.getWaybillNo()
                        + " can be delivered again from " + from + ".");
            }
        }
    }

    public StaffProfile staffOf(String email) {
        return staff.findByUserEmail(email)
                .orElseThrow(() -> new IllegalStateException("No staff profile is linked to this account."));
    }

    public List<StaffProfile> crew(Long hubId) {
        return staff.findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(hubId, StaffStatus.ACTIVE, CREW);
    }

    /** Đơn có thể đưa vào chuyến mới của bưu cục. */
    @Transactional(readOnly = true)
    public List<ShipmentOrder> pool(TripType type, Long hubId) {
        Long networkId = networks.findFirstByStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromDescVersionNoDesc(
                NetworkStatus.PUBLISHED, LocalDate.now()).map(NetworkVersion::getId).orElse(null);
        if (networkId == null) return List.of();
        return switch (type) {
            case PICKUP -> orders.awaitingPickup(OrderStatus.CONFIRMED, hubId, networkId);
            case DELIVERY -> orders.awaitingDelivery(
                    EnumSet.of(OrderStatus.IN_TRANSIT, OrderStatus.DELIVERY_FAILED, OrderStatus.RETURNING), hubId, networkId);
            case LINEHAUL -> throw new IllegalArgumentException("Linehaul trips are not supported yet.");
        };
    }

    @Transactional
    public Long create(String email, TripType type, LocalDate date, String shift, Long staffId, Long assistantId,
                       Long vehicleId, List<String> waybills) {
        Hub hub = staffOf(email).getHub();
        if (date.isBefore(LocalDate.now())) throw new IllegalArgumentException("The trip date cannot be in the past.");
        if (!SHIFTS.contains(shift)) throw new IllegalArgumentException("Choose a valid shift.");
        if (waybills == null || waybills.isEmpty()) throw new IllegalArgumentException("Choose at least one order.");
        if (staffId.equals(assistantId)) throw new IllegalArgumentException("The assistant must be another person.");

        // khóa theo thứ tự cố định: người, xe, đơn
        List<Long> crewIds = Stream.of(staffId, assistantId).filter(Objects::nonNull).sorted().toList();
        List<StaffProfile> crew = trips.lockStaff(crewIds);
        if (crew.size() != crewIds.size()) throw new IllegalArgumentException("Choose valid staff.");
        crew.forEach(s -> checkStaff(s, hub, date));
        Vehicle vehicle = trips.lockVehicle(vehicleId)
                .orElseThrow(() -> new IllegalArgumentException("Choose a valid vehicle."));
        checkVehicle(vehicle, hub, date);
        if (trips.isStaffBusy(crewIds, date, shift)) {
            throw new IllegalStateException("This staff member already has a trip in that shift.");
        }
        if (trips.isVehicleBusy(vehicleId, date, shift)) {
            throw new IllegalStateException("This vehicle already has a trip in that shift.");
        }

        // khóa đơn rồi mới kiểm tra lại, để không chạy chồng lên lúc Sender đổi hoặc hủy
        Set<String> wanted = new TreeSet<>(waybills);
        wanted.forEach(orders::lockByWaybillNo);
        List<ShipmentOrder> chosen = pool(type, hub.getId()).stream()
                .filter(o -> wanted.contains(o.getWaybillNo())).sorted(route(type)).toList();
        if (chosen.size() != wanted.size()) {
            throw new IllegalStateException("Some orders are no longer available. Reload the page and choose again.");
        }
        if (type == TripType.DELIVERY) checkRedeliveryDate(chosen, date);
        BigDecimal weight = chosen.stream().map(ShipmentOrder::getActualWeightKg).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (weight.compareTo(vehicle.getPayloadKg()) > 0) {
            throw new IllegalArgumentException("The orders weigh " + weight.stripTrailingZeros().toPlainString()
                    + " kg, over the vehicle payload of " + vehicle.getPayloadKg().stripTrailingZeros().toPlainString() + " kg.");
        }
        StaffProfile primary = crew.stream().filter(s -> s.getId().equals(staffId)).findFirst().orElseThrow();
        if (primary.getStaffType() == StaffType.DELIVERY && primary.getDailyCapacity() != null
                && stops.countOfDay(staffId, date) + chosen.size() > primary.getDailyCapacity()) {
            throw new IllegalArgumentException("This exceeds the daily capacity of " + primary.getDailyCapacity()
                    + " orders for " + primary.getFullName() + ".");
        }

        Trip trip = new Trip();
        trip.setHub(hub);
        trip.setTripType(type);
        trip.setTripDate(date);
        trip.setShiftCode(shift);
        trip.setPrimaryStaff(primary);
        trip.setAssistantStaff(crew.stream().filter(s -> s != primary).findFirst().orElse(null));
        trip.setVehicle(vehicle);
        trip.setStatus(TripStatus.DRAFT);
        trip.setPrimaryStaffResponse("PENDING");
        trip.setAssistantStaffResponse(assistantId == null ? "ACCEPTED" : "PENDING");
        trips.save(trip);
        trip.setTripCode("TRP-" + trip.getId());
        short seq = 1;
        for (ShipmentOrder o : chosen) {
            TripShipment stop = new TripShipment();
            stop.setTrip(trip);
            stop.setOrder(o);
            stop.setStopSeq(seq++);
            stop.setStopStatus(TripStopStatus.PENDING);
            stops.save(stop);
        }
        return trip.getId();
    }

    /** Chỉ hủy chuyến chưa chạy; đơn trong chuyến quay lại danh sách chờ. */
    @Transactional
    public void cancel(String email, Long tripId, String reason) {
        Long hubId = staffOf(email).getHub().getId();
        Trip trip = trips.lockById(tripId).filter(t -> t.getHub().getId().equals(hubId))
                .orElseThrow(() -> new IllegalArgumentException("Trip not found."));
        if (trip.getStatus() != TripStatus.ASSIGNED && trip.getStatus() != TripStatus.DRAFT) {
            throw new IllegalStateException("Only a trip that has not started can be cancelled.");
        }
        trip.setNote(Forms.required(reason, 255, "Reason"));
        trip.setStatus(TripStatus.CANCELLED);
    }

    @Transactional
    public void respond(String email, Long tripId, boolean accepted, String reason) {
        StaffProfile me = staffOf(email);
        Trip trip = trips.lockById(tripId).filter(t -> t.hasCrew(me))
                .orElseThrow(() -> new IllegalArgumentException("Trip not found."));
        if (trip.getStatus() != TripStatus.DRAFT) throw new IllegalStateException("This trip is no longer awaiting responses.");
        boolean primary = trip.getPrimaryStaff() != null && trip.getPrimaryStaff().getId().equals(me.getId());
        String current = primary ? trip.getPrimaryStaffResponse() : trip.getAssistantStaffResponse();
        if (!"PENDING".equals(current)) throw new IllegalStateException("You have already responded.");
        String why = accepted ? null : Forms.required(reason, 255, "Rejection reason");
        if (primary) {
            trip.setPrimaryStaffResponse(accepted ? "ACCEPTED" : "REJECTED");
            trip.setPrimaryStaffRejectReason(why);
        } else {
            trip.setAssistantStaffResponse(accepted ? "ACCEPTED" : "REJECTED");
            trip.setAssistantStaffRejectReason(why);
        }
        if ("ACCEPTED".equals(trip.getPrimaryStaffResponse()) && "ACCEPTED".equals(trip.getAssistantStaffResponse())) {
            trip.setStatus(TripStatus.ASSIGNED);
        }
    }

    @Transactional
    public void reassign(String email, Long tripId, Long primaryId, Long assistantId) {
        Hub hub = staffOf(email).getHub();
        Trip trip = trips.lockById(tripId).filter(t -> t.getHub().getId().equals(hub.getId()))
                .orElseThrow(() -> new IllegalArgumentException("Trip not found."));
        if (trip.getStatus() != TripStatus.DRAFT) throw new IllegalStateException("Only draft trips can be reassigned.");
        if (primaryId == null || primaryId.equals(assistantId)) throw new IllegalArgumentException("Choose different crew members.");
        List<Long> ids = Stream.of(primaryId, assistantId).filter(Objects::nonNull).sorted().toList();
        List<StaffProfile> crew = trips.lockStaff(ids);
        if (crew.size() != ids.size()) throw new IllegalArgumentException("Choose valid staff.");
        crew.forEach(s -> checkStaff(s, hub, trip.getTripDate()));
        if (trips.isStaffBusyExcept(ids, trip.getTripDate(), trip.getShiftCode(), tripId)) {
            throw new IllegalStateException("A crew member already has a trip in this shift.");
        }
        StaffProfile primary = crew.stream().filter(s -> s.getId().equals(primaryId)).findFirst().orElseThrow();
        StaffProfile assistant = crew.stream().filter(s -> s.getId().equals(assistantId)).findFirst().orElse(null);
        if (!Objects.equals(trip.getPrimaryStaff().getId(), primaryId)) {
            trip.setPrimaryStaff(primary);
            trip.setPrimaryStaffResponse("PENDING");
            trip.setPrimaryStaffRejectReason(null);
        }
        if (!Objects.equals(trip.getAssistantStaff() == null ? null : trip.getAssistantStaff().getId(), assistantId)) {
            trip.setAssistantStaff(assistant);
            trip.setAssistantStaffResponse(assistant == null ? "ACCEPTED" : "PENDING");
            trip.setAssistantStaffRejectReason(null);
        }
        if ("ACCEPTED".equals(trip.getPrimaryStaffResponse()) && "ACCEPTED".equals(trip.getAssistantStaffResponse())) {
            trip.setStatus(TripStatus.ASSIGNED);
        }
    }

    private static void checkStaff(StaffProfile s, Hub hub, LocalDate date) {
        if (!s.getHub().getId().equals(hub.getId()) || !CREW.contains(s.getStaffType())) {
            throw new IllegalArgumentException("Choose staff from your hub.");
        }
        if (s.getStatus() != StaffStatus.ACTIVE) throw new IllegalStateException(s.getFullName() + " is not active.");
        if (s.getStaffType() == StaffType.DRIVER && expired(s.getLicenseExpiry(), date)) {
            throw new IllegalStateException("The driving license of " + s.getFullName() + " expires before the trip date.");
        }
    }

    private static void checkVehicle(Vehicle v, Hub hub, LocalDate date) {
        if (!v.getHub().getId().equals(hub.getId())) throw new IllegalArgumentException("Choose a vehicle from your hub.");
        if (v.getStatus() != VehicleStatus.AVAILABLE) throw new IllegalStateException(v.getPlateNo() + " is not available.");
        if (expired(v.getInspectionExpiry(), date) || expired(v.getInsuranceExpiry(), date)) {
            throw new IllegalStateException("The inspection or insurance of " + v.getPlateNo() + " expires before the trip date.");
        }
    }

    private static boolean expired(LocalDate expiry, LocalDate date) {
        return expiry != null && expiry.isBefore(date);
    }

    // xếp điểm dừng theo khung giờ lấy rồi xã/phường, không gọi dịch vụ bản đồ
    private static Comparator<ShipmentOrder> route(TripType type) {
        if (type == TripType.PICKUP) {
            return Comparator.comparing(ShipmentOrder::getPickupSlot, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(o -> o.getPickupWard().getId());
        }
        return Comparator.comparing(o -> (o.getStatus() == OrderStatus.RETURNING ? o.getPickupWard() : o.getDeliveryWard()).getId());
    }
}
