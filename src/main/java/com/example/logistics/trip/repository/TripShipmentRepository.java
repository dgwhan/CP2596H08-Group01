package com.example.logistics.trip.repository;

import com.example.logistics.entities.TripShipment;
import com.example.logistics.entities.enums.TripStopStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TripShipmentRepository extends JpaRepository<TripShipment, Long> {
    @EntityGraph(attributePaths = {"trip", "order", "order.pickupWard.province", "order.deliveryWard.province"})
    @Query("select s from TripShipment s where s.id = :stopId and s.trip.id = :tripId")
    Optional<TripShipment> findStopDetail(@Param("tripId") Long tripId, @Param("stopId") Long stopId);

    @EntityGraph(attributePaths = {"order.pickupWard.province", "order.deliveryWard.province"})
    @Query("""
            select s from TripShipment s where s.trip.id = :tripId
            and (:query = '' or locate(lower(:query), lower(s.order.waybillNo)) > 0)
            and (:status = '' or cast(s.stopStatus as string) = :status)
            """)
    Page<TripShipment> searchStops(@Param("tripId") Long tripId, @Param("query") String query,
                                   @Param("status") String status, Pageable pageable);

    long countByTripId(Long tripId);
    long countByTripIdAndStopStatus(Long tripId, TripStopStatus status);

    @EntityGraph(attributePaths = {"order.pickupWard.province", "order.deliveryWard.province"})
    List<TripShipment> findByTripIdOrderByStopSeq(Long tripId);

    boolean existsByTripIdAndStopStatus(Long tripId, TripStopStatus status);

    /** Số đơn đã xếp cho một nhân sự chính trong ngày, để so với dailyCapacity. */
    @Query("""
            select count(s) from TripShipment s
            where s.trip.primaryStaff.id = :staffId and s.trip.tripDate = :date and cast(s.trip.status as string) <> 'CANCELLED'
            """)
    long countOfDay(@Param("staffId") Long staffId, @Param("date") LocalDate date);
}
