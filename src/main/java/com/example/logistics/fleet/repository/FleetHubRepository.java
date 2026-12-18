package com.example.logistics.fleet.repository;

import com.example.logistics.entities.Hub;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FleetHubRepository extends JpaRepository<Hub, Long> {
    List<Hub> findByIsActiveTrueOrderByName();
}