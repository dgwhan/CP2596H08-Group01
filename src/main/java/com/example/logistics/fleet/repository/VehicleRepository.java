package com.example.logistics.fleet.repository;

import com.example.logistics.entities.Vehicle;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    @EntityGraph(attributePaths = "hub")
    List<Vehicle> findByPlateNoContainingIgnoreCaseOrderByPlateNo(String plateNo);

    @EntityGraph(attributePaths = "hub")
    Optional<Vehicle> findWithHubById(Long id);

    boolean existsByPlateNo(String plateNo);

    boolean existsByPlateNoAndIdNot(String plateNo, Long id);
}