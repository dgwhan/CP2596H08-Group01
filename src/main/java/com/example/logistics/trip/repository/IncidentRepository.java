package com.example.logistics.trip.repository;

import com.example.logistics.entities.Incident;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface IncidentRepository extends JpaRepository<Incident, Long> {
    @Query(value = "select nextval('app_id_seq')", nativeQuery = true)
    long nextId();
}
