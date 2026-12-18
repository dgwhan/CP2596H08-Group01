package com.example.logistics.pricing.repository;

import com.example.logistics.entities.NetworkVersion;
import com.example.logistics.entities.enums.NetworkStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface NetworkVersionRepository extends JpaRepository<NetworkVersion, Long> {
    Optional<NetworkVersion> findFirstByStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromDescVersionNoDesc(
            NetworkStatus status, LocalDate date);
}
