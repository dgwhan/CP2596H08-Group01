package com.example.logistics.location;

import com.example.logistics.entities.WardCatalog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WardCatalogRepository extends JpaRepository<WardCatalog, Long> {
    List<WardCatalog> findByProvinceIdAndIsActiveTrueOrderByName(Long provinceId);

    Optional<WardCatalog> findByCodeIgnoreCaseAndIsActiveTrue(String code);
}
