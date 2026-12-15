package com.example.logistics.sender.repository;

import com.example.logistics.entities.ContractAppendix;
import com.example.logistics.entities.enums.AppendixStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContractAppendixRepository extends JpaRepository<ContractAppendix, Long> {
    List<ContractAppendix> findByContractIdAndStatusNotOrderByEffectiveFromDesc(Long contractId, AppendixStatus status);
}
