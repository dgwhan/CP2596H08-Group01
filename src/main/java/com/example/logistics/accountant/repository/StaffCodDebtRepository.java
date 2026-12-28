package com.example.logistics.accountant.repository;

import com.example.logistics.entities.StaffCodDebt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import com.example.logistics.entities.enums.DebtStatus;

public interface StaffCodDebtRepository extends JpaRepository<StaffCodDebt, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from StaffCodDebt d where d.id = :id")
    Optional<StaffCodDebt> findWithLockById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"staff", "remittance"})
    @Query("select d from StaffCodDebt d where d.id = :id")
    Optional<StaffCodDebt> findDetailsById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"staff", "remittance"})
    @Query(value = "select d from StaffCodDebt d join d.staff s "
            + "where (:keyword = '' or lower(coalesce(s.employeeCode, '')) like lower(concat('%', :keyword, '%')) "
            + "or lower(coalesce(s.fullName, '')) like lower(concat('%', :keyword, '%'))) "
            + "and (:status = '' or cast(d.status as string) = :status) order by d.createdAt desc, d.id desc",
            countQuery = "select count(d.id) from StaffCodDebt d join d.staff s "
                    + "where (:keyword = '' or lower(coalesce(s.employeeCode, '')) like lower(concat('%', :keyword, '%')) "
                    + "or lower(coalesce(s.fullName, '')) like lower(concat('%', :keyword, '%'))) "
                    + "and (:status = '' or cast(d.status as string) = :status)")
    Page<StaffCodDebt> search(@Param("keyword") String keyword, @Param("status") String status, Pageable pageable);
}
