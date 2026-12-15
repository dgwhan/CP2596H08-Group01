package com.example.logistics.pricing.repository;

import com.example.logistics.entities.ContractScope;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContractScopeRepository extends JpaRepository<ContractScope, Long> {
    List<ContractScope> findByContractId(Long contractId);
}
