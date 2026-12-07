package com.example.logistics.tracking.repository;

import com.example.logistics.entities.ShipmentOrder;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ShipmentOrderRepository extends JpaRepository<ShipmentOrder, Long> {
    // tải sẵn phường + tỉnh vì open-in-view=false
    @EntityGraph(attributePaths = {"pickupWard.province", "deliveryWard.province"})
    Optional<ShipmentOrder> findByWaybillNo(String waybillNo);
}
