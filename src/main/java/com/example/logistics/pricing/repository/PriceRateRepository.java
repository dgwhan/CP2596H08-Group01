package com.example.logistics.pricing.repository;

import com.example.logistics.entities.PriceRate;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PriceRateRepository extends JpaRepository<PriceRate, Long> {
    @EntityGraph(attributePaths = {"fromZone", "toZone"})
    List<PriceRate> findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(Long priceTableId);

    int countByPriceTableId(Long id);

    void deleteByPriceTableId(Long priceTableId);
}
