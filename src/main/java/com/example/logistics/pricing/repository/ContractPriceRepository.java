package com.example.logistics.pricing.repository;

import com.example.logistics.entities.Contract;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ContractPriceRepository extends JpaRepository<Contract, Long> {
    @EntityGraph(attributePaths = {"customer", "priceTable", "nextPriceTable", "nextConfirmedBy"})
    List<Contract> findAllByOrderByContractNoAsc();

    @EntityGraph(attributePaths = {"customer", "priceTable", "nextPriceTable", "nextConfirmedBy"})
    Optional<Contract> findWithPriceScheduleById(Long id);

    @Query("""
            select distinct c from Contract c
            join fetch c.customer customer
            left join fetch c.priceTable currentTable
            left join fetch c.nextPriceTable nextTable
            where c.priceTable.id = :tableId or c.nextPriceTable.id = :tableId
            order by c.contractNo
            """)
    List<Contract> findPriceImpacts(@Param("tableId") Long tableId);
}
