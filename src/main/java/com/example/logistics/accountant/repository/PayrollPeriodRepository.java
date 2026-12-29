package com.example.logistics.accountant.repository;

import com.example.logistics.entities.PayrollPeriod;
import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.enums.PayrollStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PayrollPeriodRepository extends JpaRepository<PayrollPeriod, Long> {
    List<PayrollPeriod> findAllByOrderByFromDateDescIdDesc();

    Optional<PayrollPeriod> findByFromDateAndStaffType(LocalDate fromDate, com.example.logistics.entities.enums.StaffType staffType);

    List<PayrollPeriod> findByStatusInAndIdNotOrderByFromDateDescIdDesc(List<PayrollStatus> statuses, Long excludedId);

    @Query("""
            select case when count(line) > 0 then true else false end
            from PayrollLine line
            where line.staff.id = :staffId
              and line.period.status <> :cancelled
              and line.period.fromDate <= :toDate
              and line.period.toDate >= :fromDate
            """)
    boolean hasOverlappingPeriodForStaff(@Param("staffId") Long staffId,
                                         @Param("fromDate") LocalDate fromDate,
                                         @Param("toDate") LocalDate toDate,
                                         @Param("cancelled") PayrollStatus cancelled);
}
