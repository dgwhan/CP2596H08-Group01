package com.example.logistics.trip.repository;

import com.example.logistics.entities.ScanEvent;
import com.example.logistics.entities.enums.ScanResult;
import com.example.logistics.entities.enums.ScanType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ScanEventRepository extends JpaRepository<ScanEvent, Long> {
    int countByOrderIdAndScanTypeAndScanResult(Long orderId, ScanType type, ScanResult result);

    @EntityGraph(attributePaths = "hub")
    Optional<ScanEvent> findFirstByOrderIdAndScanTypeInOrderByIdDesc(Long orderId, Collection<ScanType> types);

    @EntityGraph(attributePaths = "order")
    List<ScanEvent> findTop20ByHubIdAndScanTypeInOrderByIdDesc(Long hubId, Collection<ScanType> types);
}
