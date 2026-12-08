package com.example.logistics.sender.repository;

import com.example.logistics.entities.ContractAppendix;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContractAppendixRepository extends JpaRepository<ContractAppendix, Long> {
    List<ContractAppendix> findByContractIdOrderByEffectiveFromDesc(Long contractId);
}
