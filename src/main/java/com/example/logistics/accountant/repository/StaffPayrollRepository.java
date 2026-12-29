package com.example.logistics.accountant.repository;

import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.entities.enums.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.time.LocalDate;
import java.time.Instant;

public interface StaffPayrollRepository extends JpaRepository<StaffProfile, Long> {
    // Lock the candidate rows so two requests cannot open overlapping periods at once.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select s
            from StaffProfile s
            join fetch s.user u
            where (u.status = :status or s.id in :workedIds)
              and s.staffType in :types
              and (s.employmentStartDate is null or s.employmentStartDate <= :periodEnd)
              and u.createdAt < :accountCreatedBefore
            order by s.staffType, u.email
            """)
    List<StaffProfile> findPayrollCandidates(@Param("status") UserStatus status,
                                             @Param("types") List<StaffType> types,
                                             @Param("periodEnd") LocalDate periodEnd,
                                             @Param("accountCreatedBefore") Instant accountCreatedBefore,
                                             @Param("workedIds") List<Long> workedIds);
}
