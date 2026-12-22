package com.example.logistics.accountant.repository;

import com.example.logistics.entities.PayrollLineItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayrollLineItemRepository extends JpaRepository<PayrollLineItem, Long> {
    @Modifying
    @Query("""
            delete from PayrollLineItem item
            where item.payrollLine.id in (select line.id from PayrollLine line where line.period.id = :periodId)
            """)
    void deleteByPeriodId(@Param("periodId") Long periodId);
}