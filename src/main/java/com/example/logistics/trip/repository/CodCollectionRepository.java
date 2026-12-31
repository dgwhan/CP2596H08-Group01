package com.example.logistics.trip.repository;

import com.example.logistics.entities.CodCollection;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface CodCollectionRepository extends JpaRepository<CodCollection, Long> {
    List<CodCollection> findByOrderIdIn(Collection<Long> orderIds);
}
