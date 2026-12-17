package com.example.logistics.fleet.repository;

import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.enums.StaffType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface DriverRepository extends JpaRepository<StaffProfile, Long> {
    @Query("""
            select s from StaffProfile s join fetch s.hub
            where s.staffType = :type
              and (lower(s.fullName) like lower(concat('%', :q, '%'))
                or lower(s.employeeCode) like lower(concat('%', :q, '%')))
            order by s.employeeCode""")
    List<StaffProfile> search(StaffType type, String q);

    @Query("select s from StaffProfile s join fetch s.hub where s.id = :id and s.staffType = :type")
    Optional<StaffProfile> findOne(Long id, StaffType type);

    boolean existsByEmployeeCode(String employeeCode);

    boolean existsByEmployeeCodeAndIdNot(String employeeCode, Long id);

    boolean existsByLicenseNo(String licenseNo);

    boolean existsByLicenseNoAndIdNot(String licenseNo, Long id);
}