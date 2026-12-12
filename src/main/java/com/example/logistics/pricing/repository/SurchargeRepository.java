package com.example.logistics.pricing.repository;

import com.example.logistics.entities.Surcharge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SurchargeRepository extends JpaRepository<Surcharge, Long> {
    List<Surcharge> findByPriceTableIdAndIsActiveTrueOrderByCode(Long priceTableId);
    List<Surcharge> findByPriceTableIdOrderByCodeAsc(Long priceTableId);
    boolean existsByPriceTableIdAndCodeIgnoreCase(Long priceTableId, String code);
    void deleteByPriceTableId(Long priceTableId);
}
