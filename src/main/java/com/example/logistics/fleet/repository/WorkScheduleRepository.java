package com.example.logistics.fleet.repository;

import com.example.logistics.entities.WorkSchedule;
import com.example.logistics.entities.enums.ScheduleStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorkScheduleRepository extends JpaRepository<WorkSchedule, Long> {

    List<WorkSchedule> findByHub_IdOrderByFromDateDesc(Long hubId);

    List<WorkSchedule> findByHub_IdAndFromDateLessThanEqualAndToDateGreaterThanEqualOrderByFromDateAsc(
            Long hubId,
            LocalDate toDate,
            LocalDate fromDate
    );

    Optional<WorkSchedule> findByHub_IdAndFromDateAndToDateAndVersionNo(
            Long hubId,
            LocalDate fromDate,
            LocalDate toDate,
            Integer versionNo
    );

    boolean existsByHub_IdAndFromDateAndToDateAndVersionNo(
            Long hubId,
            LocalDate fromDate,
            LocalDate toDate,
            Integer versionNo
    );

    List<WorkSchedule> findByHub_IdAndStatusOrderByFromDateDesc(
            Long hubId,
            ScheduleStatus status
    );
}
