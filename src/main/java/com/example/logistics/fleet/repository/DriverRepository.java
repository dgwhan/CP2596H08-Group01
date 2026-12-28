package com.example.logistics.fleet.repository;

import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DriverRepository extends JpaRepository<StaffProfile, Long> {

    @Query("""
            select s from StaffProfile s join fetch s.hub
            where s.staffType = :type
              and (lower(s.fullName) like lower(concat('%', :q, '%'))
                or lower(s.employeeCode) like lower(concat('%', :q, '%')))
            order by s.employeeCode
            """)
    List<StaffProfile> search(
            @Param("type") StaffType type,
            @Param("q") String q
    );

    @Query("""
            select s from StaffProfile s
            join fetch s.hub
            where s.id = :id and s.staffType = :type
            """)
    Optional<StaffProfile> findOne(
            @Param("id") Long id,
            @Param("type") StaffType type
    );

    // Find staff by login email
    @Query("""
            select s from StaffProfile s
            join fetch s.hub
            join fetch s.user u
            where lower(u.email) = lower(:email)
            """)
    Optional<StaffProfile> findByUserEmail(@Param("email") String email);

    // Find staff by employee code
    Optional<StaffProfile> findByEmployeeCode(String employeeCode);

    // Find active Driver and Delivery in a hub
    List<StaffProfile> findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
            Long hubId,
            StaffStatus status,
            List<StaffType> staffTypes
    );

    boolean existsByEmployeeCode(String employeeCode);

    boolean existsByEmployeeCodeAndIdNot(String employeeCode, Long id);

    boolean existsByLicenseNo(String licenseNo);

    boolean existsByLicenseNoAndIdNot(String licenseNo, Long id);
}
