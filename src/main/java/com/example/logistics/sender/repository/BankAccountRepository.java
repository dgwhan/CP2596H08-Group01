package com.example.logistics.sender.repository;

import com.example.logistics.entities.BankAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {
    List<BankAccount> findByCustomerId(Long customerId);

    List<BankAccount> findByCustomerIdOrderByIsDefaultDescEffectiveFromDescIdDesc(Long customerId);

    @Query("select b from BankAccount b where b.customer.id = :customerId and b.isDefault = true and b.isActive = true")
    List<BankAccount> findActiveDefaultByCustomerId(@Param("customerId") Long customerId);
}
