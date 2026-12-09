package com.example.logistics.pricing.repository;

import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.enums.PriceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PriceTableRepository extends JpaRepository<PriceTable, Long> {
    List<PriceTable> findAllByOrderByEffectiveFromDescIdDesc();

    boolean existsByCodeIgnoreCase(String code);

    List<PriceTable> findByStatus(PriceStatus status);
}