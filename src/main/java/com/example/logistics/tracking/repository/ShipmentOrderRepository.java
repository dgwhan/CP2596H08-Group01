package com.example.logistics.tracking.repository;

import com.example.logistics.entities.DeliveryAttempt;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ShipmentOrderRepository extends JpaRepository<ShipmentOrder, Long> {
    // tải sẵn phường + tỉnh vì open-in-view=false
    @EntityGraph(attributePaths = {"pickupWard.province", "deliveryWard.province"})
    Optional<ShipmentOrder> findByWaybillNo(String waybillNo);

    @EntityGraph(attributePaths = {"pickupWard.province", "deliveryWard.province", "priceTable"})
    Optional<ShipmentOrder> findByWaybillNoAndCustomerId(String waybillNo, Long customerId);

    @EntityGraph(attributePaths = "deliveryWard.province")
    Page<ShipmentOrder> findByCustomerId(Long customerId, Pageable page);

    @EntityGraph(attributePaths = "deliveryWard.province")
    Page<ShipmentOrder> findByCustomerIdAndStatus(Long customerId, OrderStatus status, Pageable page);

    @EntityGraph(attributePaths = {"customer", "pickupWard.province", "deliveryWard.province"})
    Page<ShipmentOrder> findByStatus(OrderStatus status, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ShipmentOrder o where o.waybillNo = :waybillNo")
    Optional<ShipmentOrder> lockByWaybillNo(@Param("waybillNo") String waybillNo);

    /** Cờ tạm giữ khỏi kỳ đối soát COD (ACC-4). Cập nhật riêng một cột để không ghi đè thay đổi khác trên đơn. */
    @Modifying
    @Query("update ShipmentOrder o set o.holdFromRecon = :hold where o.id = :orderId")
    void setHoldFromRecon(@Param("orderId") Long orderId, @Param("hold") boolean hold);

    @Query("select o.contract.complaintDeadlineDays from ShipmentOrder o where o.id = :orderId")
    short complaintDeadlineDays(@Param("orderId") Long orderId);

    @Query(value = "select exists (select 1 from trip_shipment s join trip t on t.id = s.trip_id "
            + "where s.order_id = :orderId and s.stop_status in ('PENDING', 'ARRIVED') and t.status <> 'CANCELLED')",
            nativeQuery = true)
    boolean isInTrip(@Param("orderId") Long orderId);

    /** DSP-3: đơn chờ lấy trong vùng của bưu cục, chưa vào chuyến. */
    // shortcut: tải hết đơn chờ của bưu cục, phân trang khi một bưu cục có hơn vài trăm đơn chờ cùng lúc
    @EntityGraph(attributePaths = {"pickupWard.province", "deliveryWard.province"})
    @Query("""
            select o from ShipmentOrder o
            where o.status = :status
              and exists (select 1 from ServiceArea a where a.ward = o.pickupWard
                  and a.hub.id = :hubId and a.networkVersion.id = :networkId)
              and not exists (select 1 from TripShipment s where s.order = o
                  and cast(s.stopStatus as string) in ('PENDING', 'ARRIVED') and cast(s.trip.status as string) <> 'CANCELLED')
            order by o.pickupDate, o.id
            """)
    List<ShipmentOrder> awaitingPickup(@Param("status") OrderStatus status, @Param("hubId") Long hubId,
                                       @Param("networkId") Long networkId);

    /** DSP-3: kiện đang nằm tại bưu cục (lần quét cuối là nhập) và bưu cục phụ trách nơi giao, hoặc nơi lấy nếu hoàn hàng. Bỏ đơn đang chờ duyệt yêu cầu của Sender. */
    @EntityGraph(attributePaths = {"pickupWard.province", "deliveryWard.province"})
    @Query("""
            select o from ShipmentOrder o
            where o.status in :statuses
              and exists (select 1 from ServiceArea a where a.hub.id = :hubId and a.networkVersion.id = :networkId
                  and ((cast(o.status as string) = 'RETURNING' and a.ward = o.pickupWard)
                    or (cast(o.status as string) <> 'RETURNING' and a.ward = o.deliveryWard)))
              and exists (select 1 from ScanEvent e where e.order = o and e.hub.id = :hubId and cast(e.scanType as string) = 'HUB_IN'
                  and not exists (select 1 from ScanEvent later where later.order = o and later.id > e.id
                      and cast(later.scanType as string) in ('HUB_IN', 'HUB_OUT')))
              and not exists (select 1 from OrderChangeRequest r where r.order = o and cast(r.status as string) = 'PENDING')
              and not exists (select 1 from TripShipment s where s.order = o
                  and cast(s.stopStatus as string) in ('PENDING', 'ARRIVED') and cast(s.trip.status as string) <> 'CANCELLED')
            order by o.id
            """)
    List<ShipmentOrder> awaitingDelivery(@Param("statuses") Collection<OrderStatus> statuses, @Param("hubId") Long hubId,
                                         @Param("networkId") Long networkId);

    /** EXE-4: các lần giao của đơn, mới nhất trước. */
    @Query("select a from DeliveryAttempt a where a.order.id = :orderId order by a.id desc")
    List<DeliveryAttempt> deliveryAttempts(@Param("orderId") Long orderId);

    @Query(value = "select 'KG' || lpad(nextval('waybill_no_seq')::text, 10, '0')", nativeQuery = true)
    String nextWaybillNo();
}
