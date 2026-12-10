package com.example.logistics.pricing.repository;

import com.example.logistics.entities.PricingZone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PricingZoneRepository extends JpaRepository<PricingZone, Long> {
    List<PricingZone> findAllByOrderByCodeAsc();
    Optional<PricingZone> findByCodeIgnoreCase(String code);
}
