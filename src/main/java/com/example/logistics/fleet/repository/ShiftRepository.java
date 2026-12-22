
package com.example.logistics.fleet.repository;

import com.example.logistics.entities.Shift;
import com.example.logistics.entities.WorkSchedule;
import com.example.logistics.entities.enums.ScheduleStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface ShiftRepository extends JpaRepository<Shift, Long> {

    List<Shift> findByScheduleOrderByWorkDateAscStartTimeAsc(
            WorkSchedule schedule
    );

    @Query("""
            select s from Shift s
            join fetch s.staff
            where s.schedule.id = :scheduleId
            order by s.workDate asc, s.startTime asc
            """)
    List<Shift> findBySchedule_IdOrderByWorkDateAscStartTimeAsc(
            @Param("scheduleId") Long scheduleId
    );

    List<Shift> findBySchedule_Hub_IdAndWorkDateBetweenOrderByWorkDateAscStartTimeAsc(
            Long hubId,
            LocalDate fromDate,
            LocalDate toDate
    );

    List<Shift> findByStaff_IdAndWorkDateBetweenOrderByWorkDateAscStartTimeAsc(
            Long staffId,
            LocalDate fromDate,
            LocalDate toDate
    );

    @Query("""
            select count(s) > 0
            from Shift s
            where s.staff.id = :staffId
              and s.workDate = :workDate
              and s.startTime < :endTime
              and s.endTime > :startTime
              and s.schedule.status <> :cancelledStatus
              and (:excludeShiftId is null or s.id <> :excludeShiftId)
            """)
    boolean existsOverlappingShift(
            @Param("staffId") Long staffId,
            @Param("workDate") LocalDate workDate,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("cancelledStatus") ScheduleStatus cancelledStatus,
            @Param("excludeShiftId") Long excludeShiftId
    );
    @Query("""
        select s from Shift s
        join fetch s.schedule ws
        where s.staff.id = :staffId
          and ws.status = :status
        order by s.workDate asc, s.startTime asc
        """)
     List<Shift> findMyShiftsByScheduleStatus(
            @Param("staffId") Long staffId,
            @Param("status") ScheduleStatus status
);
}
