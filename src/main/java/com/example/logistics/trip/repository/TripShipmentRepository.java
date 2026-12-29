package com.example.logistics.trip.repository;

import com.example.logistics.entities.TripShipment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TripShipmentRepository extends JpaRepository<TripShipment, Long> {

    boolean existsByOrder_Id(Long orderId);

    @EntityGraph(attributePaths = {
            "order",
            "order.pickupWard"
    })
    List<TripShipment> findByTrip_IdOrderByStopSeqAsc(Long tripId);
}