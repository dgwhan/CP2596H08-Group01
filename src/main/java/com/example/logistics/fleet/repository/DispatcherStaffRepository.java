package com.example.logistics.fleet.repository;

import com.example.logistics.entities.StaffProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface DispatcherStaffRepository extends JpaRepository<StaffProfile, Long> {
    @Query("select s from StaffProfile s join fetch s.hub join fetch s.user u where lower(u.email) = lower(:email)")
    Optional<StaffProfile> findByLoginEmail(String email);
}