package com.example.logistics.accountant.repository;

import com.example.logistics.entities.PayrollAdjustment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayrollAdjustmentRepository extends JpaRepository<PayrollAdjustment, Long> {
    @EntityGraph(attributePaths = {"sourcePeriod", "createdBy"})
    List<PayrollAdjustment> findByPayrollLineIdInOrderByIdAsc(List<Long> payrollLineIds);

    Optional<PayrollAdjustment> findByIdAndPayrollLineId(Long id, Long payrollLineId);
}

