package com.example.logistics.accountant.repository;

import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.CustomerType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** Provides sender lookups for receivables payments. */
public interface ArCustomerRepository extends JpaRepository<Customer, Long> {
    /** Returns customers in name order for the payment form. */
    List<Customer> findByCustomerTypeOrderByNameAsc(CustomerType type);

    /** Locks the sender while a payment is allocated. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.id = :id")
    Optional<Customer> lockById(@Param("id") Long id);
}
