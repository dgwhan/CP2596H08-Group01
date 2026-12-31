package com.example.logistics.trip.repository;

import com.example.logistics.entities.TripShipment;
import com.example.logistics.entities.enums.TripStopStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TripShipmentRepository extends JpaRepository<TripShipment, Long> {

    @EntityGraph(attributePaths = {
            "order.pickupWard.province",
            "order.deliveryWard.province"
    })
    List<TripShipment> findByTripIdOrderByStopSeq(Long tripId);

    boolean existsByTripIdAndStopStatus(Long tripId, TripStopStatus status);

    @Query("""
            select count(s) from TripShipment s
            where s.trip.primaryStaff.id = :staffId
              and s.trip.tripDate = :date
              and cast(s.trip.status as string) <> 'CANCELLED'
            """)
    long countOfDay(@Param("staffId") Long staffId,
                    @Param("date") LocalDate date);

    boolean existsByOrder_Id(Long orderId);

    @EntityGraph(attributePaths = {
            "order",
            "order.pickupWard"
    })
    List<TripShipment> findByTrip_IdOrderByStopSeqAsc(Long tripId);
}
