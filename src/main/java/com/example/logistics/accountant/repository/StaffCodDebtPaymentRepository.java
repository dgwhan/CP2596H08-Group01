package com.example.logistics.accountant.repository;

import com.example.logistics.entities.StaffCodDebtPayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.List;

public interface StaffCodDebtPaymentRepository extends JpaRepository<StaffCodDebtPayment, Long> {
    @EntityGraph(attributePaths = "receivedBy")
    List<StaffCodDebtPayment> findByDebtIdOrderByPaidAtDescIdDesc(Long debtId);
}
