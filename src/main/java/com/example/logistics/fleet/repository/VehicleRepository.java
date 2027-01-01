package com.example.logistics.fleet.repository;

import com.example.logistics.entities.enums.VehicleStatus;
import com.example.logistics.entities.Vehicle;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    @EntityGraph(attributePaths = "hub")
    List<Vehicle> findByPlateNoContainingIgnoreCaseOrderByPlateNo(String plateNo);

    @EntityGraph(attributePaths = "hub")
    Optional<Vehicle> findWithHubById(Long id);

    @EntityGraph(attributePaths = "hub")
    List<Vehicle> findByHub_IdAndStatusAndPayloadKgGreaterThanEqualOrderByPlateNo(
            Long hubId,
            VehicleStatus status,
            BigDecimal requiredPayloadKg
    );

    long countByHub_IdAndStatusIn(Long hubId, List<VehicleStatus> statuses);

    boolean existsByPlateNo(String plateNo);

    boolean existsByPlateNoAndIdNot(String plateNo, Long id);
}
