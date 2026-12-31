package com.example.logistics.pricing.repository;

import com.example.logistics.entities.ServiceArea;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ServiceAreaRepository extends JpaRepository<ServiceArea, Long> {

    Optional<ServiceArea> findFirstByNetworkVersionIdAndWardId(
            Long networkVersionId, Long wardId);

    List<ServiceArea> findByNetworkVersion_IdAndHub_Id(
            Long networkVersionId, Long hubId);
}