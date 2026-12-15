package com.example.logistics.sender.repository;

import com.example.logistics.entities.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
    boolean existsByTaxCodeAndIdNot(String taxCode, Long id);
}
