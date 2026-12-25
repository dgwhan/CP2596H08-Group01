package com.example.logistics.tracking.repository;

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
            + "where s.order_id = :orderId and t.status <> 'CANCELLED')", nativeQuery = true)
    boolean isInTrip(@Param("orderId") Long orderId);

    @Query(value = "select 'KG' || lpad(nextval('waybill_no_seq')::text, 10, '0')", nativeQuery = true)
    String nextWaybillNo();
}
