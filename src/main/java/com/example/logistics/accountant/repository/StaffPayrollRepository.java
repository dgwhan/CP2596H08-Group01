package com.example.logistics.accountant.repository;

import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.entities.enums.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StaffPayrollRepository extends JpaRepository<StaffProfile, Long> {
    @Query("select s from StaffProfile s join fetch s.user u " +
            "where u.status = :status and s.staffType in :types order by s.staffType, u.email")
    List<StaffProfile> findPayrollCandidates(@Param("status") UserStatus status,
                                            @Param("types") List<StaffType> types);
}
