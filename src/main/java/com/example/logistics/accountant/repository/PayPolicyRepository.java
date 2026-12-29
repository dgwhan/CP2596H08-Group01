package com.example.logistics.accountant.repository;

import com.example.logistics.entities.PayPolicy;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.entities.enums.PayrollStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public interface PayPolicyRepository extends JpaRepository<PayPolicy, Long> {
    java.util.Optional<PayPolicy> findFirstByStaffTypeOrderByEffectiveFromDescIdDesc(StaffType staffType);
    List<PayPolicy> findAllByOrderByEffectiveFromDescIdDesc();

    @Query("""
            select distinct policy.staffType
            from PayPolicy policy
            """)
    Set<StaffType> findStaffTypesWithPolicies();

    @Query("""
            select p from PayPolicy p
             where p.staffType = :staffType
               and p.effectiveFrom <= :fromDate
               and (p.effectiveTo is null or p.effectiveTo >= :toDate)
            """)
    List<PayPolicy> findCovering(@Param("staffType") StaffType staffType,
                                 @Param("fromDate") LocalDate fromDate,
                                 @Param("toDate") LocalDate toDate);

    @Query("""
            select p from PayPolicy p
             where p.staffType = :staffType
               and p.effectiveFrom <= :toDate
               and (p.effectiveTo is null or p.effectiveTo >= :fromDate)
             order by p.effectiveFrom asc
            """)
    List<PayPolicy> findIntersecting(@Param("staffType") StaffType staffType,
                                     @Param("fromDate") LocalDate fromDate,
                                     @Param("toDate") LocalDate toDate);

    @Query("""
            select p from PayPolicy p
             where p.staffType = :staffType
               and p.effectiveFrom <= :effectiveTo
               and (p.effectiveTo is null or p.effectiveTo >= :effectiveFrom)
               and (:excludeId is null or p.id <> :excludeId)
             order by p.effectiveFrom desc
            """)
    List<PayPolicy> findOverlapping(@Param("staffType") StaffType staffType,
                                    @Param("effectiveFrom") LocalDate effectiveFrom,
                                    @Param("effectiveTo") LocalDate effectiveTo,
                                    @Param("excludeId") Long excludeId);

    @Query("""
            select distinct line.payPolicy.id
            from PayrollLine line
            where line.period.status <> :cancelled
              and line.period.calculatedAt is not null
            """)
    Set<Long> findPolicyIdsInUse(@Param("cancelled") PayrollStatus cancelled);

    @Query("""
            select distinct line.payPolicy.id
            from PayrollLine line
            """)
    Set<Long> findReferencedPolicyIds();

    @Query("""
            select distinct line.payPolicy.id
            from PayrollLine line
            where line.period.status <> :cancelled
            """)
    Set<Long> findPolicyIdsInActivePeriods(@Param("cancelled") PayrollStatus cancelled);

    @Query("""
            select case when count(line) > 0 then true else false end
            from PayrollLine line
            where line.payPolicy.id = :id
            """)
    boolean isReferenced(@Param("id") Long id);

    @Query("""
            select case when count(line) > 0 then true else false end
            from PayrollLine line
            where line.payPolicy.id = :id
              and line.period.status <> :cancelled
              and line.period.calculatedAt is not null
            """)
    boolean isInUse(@Param("id") Long id, @Param("cancelled") PayrollStatus cancelled);

    @Query("""
            select max(line.period.toDate)
            from PayrollLine line
            where line.payPolicy.id = :id
              and line.period.status <> :cancelled
              and line.period.calculatedAt is not null
            """)
    LocalDate findLatestUsedPeriodEnd(@Param("id") Long id, @Param("cancelled") PayrollStatus cancelled);
}
