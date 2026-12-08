package com.example.logistics.sender.repository;

import com.example.logistics.entities.Surcharge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SurchargeRepository extends JpaRepository<Surcharge, Long> {
    List<Surcharge> findByPriceTableIdAndIsActiveTrueOrderByCode(Long priceTableId);
}
