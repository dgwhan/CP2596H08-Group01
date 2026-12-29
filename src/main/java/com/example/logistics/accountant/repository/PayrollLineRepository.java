package com.example.logistics.accountant.repository;

import com.example.logistics.entities.PayrollLine;
import com.example.logistics.entities.enums.ItemType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PayrollLineRepository extends JpaRepository<PayrollLine, Long> {
    @Query("""
            select line
            from PayrollLine line
            join fetch line.period period
            left join fetch period.createdBy
            join fetch line.staff staff
            join fetch staff.user
            left join fetch staff.hub
            join fetch line.payPolicy
            where line.id = :lineId and period.id = :periodId
            """)
    Optional<PayrollLine> findDetailByIdAndPeriodId(@Param("lineId") Long lineId,
                                                    @Param("periodId") Long periodId);
    @Query("""
            select line.period.id as periodId,
                   count(line.id) as staffCount,
                   coalesce(sum(line.netPay), 0) as totalNetPay
            from PayrollLine line
            group by line.period.id
            """)
    List<PayrollPeriodTotals> findPeriodTotals();

    @Query("""
            select line
            from PayrollLine line
            join fetch line.staff staff
            join fetch staff.user
            join fetch line.payPolicy
            where line.period.id = :periodId
            order by staff.staffType, staff.user.email
            """)
    List<PayrollLine> findAllDetailsByPeriodId(@Param("periodId") Long periodId);

    @Query("""
            select line.id as lineId,
                   sum(case when item.itemType = :orderType then 1 else 0 end) as orderCount,
                   sum(case when item.itemType = :tripType then 1 else 0 end) as tripCount
            from PayrollLineItem item
            join item.payrollLine line
            where line.period.id = :periodId
            group by line.id
            """)
    List<PayrollLineActivityCounts> findActivityCounts(@Param("periodId") Long periodId,
                                                       @Param("orderType") ItemType orderType,
                                                       @Param("tripType") ItemType tripType);
}
