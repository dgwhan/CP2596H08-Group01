package com.example.logistics.trip.repository;

import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.Trip;
import com.example.logistics.entities.Vehicle;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {
    @EntityGraph(attributePaths = {"vehicle", "primaryStaff", "assistantStaff"})
    List<Trip> findByHub_IdOrderByTripDateDescIdDesc(Long hubId);

    @EntityGraph(attributePaths = {"vehicle", "primaryStaff"})
    Page<Trip> findByHubId(Long hubId, Pageable page);

    @EntityGraph(attributePaths = {"hub", "vehicle", "primaryStaff", "assistantStaff"})
    Optional<Trip> findWithCrewById(Long id);

    @EntityGraph(attributePaths = {"vehicle"})
    @Query("""
            select t from Trip t left join t.assistantStaff a
            where (t.primaryStaff.id = :staffId or a.id = :staffId) and cast(t.status as string) <> 'CANCELLED'
            """)
    Page<Trip> findMine(@Param("staffId") Long staffId, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trip t where t.id = :id")
    Optional<Trip> lockById(@Param("id") Long id);

    // khóa người và xe: hai Dispatcher xếp cùng lúc không tạo chuyến trùng ca
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from StaffProfile s where s.id in :ids order by s.id")
    List<StaffProfile> lockStaff(@Param("ids") List<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id")
    Optional<Vehicle> lockVehicle(@Param("id") Long id);

    @Query("""
            select count(t) > 0 from Trip t left join t.assistantStaff a
            where t.tripDate = :date and t.shiftCode = :shift and cast(t.status as string) <> 'CANCELLED'
              and (t.primaryStaff.id in :staffIds or a.id in :staffIds)
            """)
    boolean isStaffBusy(@Param("staffIds") List<Long> staffIds, @Param("date") LocalDate date, @Param("shift") String shift);

    @Query("""
            select count(t) > 0 from Trip t
            where t.tripDate = :date and t.shiftCode = :shift and cast(t.status as string) <> 'CANCELLED'
              and t.vehicle.id = :vehicleId
            """)
    boolean isVehicleBusy(@Param("vehicleId") Long vehicleId, @Param("date") LocalDate date, @Param("shift") String shift);

    @Query("""
            select count(t) > 0 from Trip t left join t.assistantStaff a
            where t.id <> :tripId and t.tripDate = :date and t.shiftCode = :shift
            and cast(t.status as string) <> 'CANCELLED'
            and (t.primaryStaff.id in :staffIds or a.id in :staffIds)
            """)
    boolean isStaffBusyExcept(@Param("staffIds") List<Long> staffIds, @Param("date") LocalDate date,
                              @Param("shift") String shift, @Param("tripId") Long tripId);

    @Query("select v from Vehicle v where v.hub.id = :hubId and cast(v.status as string) = 'AVAILABLE' order by v.plateNo")
    List<Vehicle> availableVehicles(@Param("hubId") Long hubId);
}
