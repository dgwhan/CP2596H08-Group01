package com.example.logistics.accountant.repository;

import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.CustomerType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** Provides sender lookups for receivables payments. */
public interface ArCustomerRepository extends JpaRepository<Customer, Long> {
    /** Searches business senders by code or name, with a bounded result page. */
    @Query("""
            select c from Customer c where c.customerType = :type
            and (locate(lower(:query), lower(c.code)) > 0 or locate(lower(:query), lower(c.name)) > 0)
            order by c.name, c.id
            """)
    List<Customer> searchSenders(@Param("type") CustomerType type, @Param("query") String query, Pageable page);

    /** Returns customers in name order for the payment form. */
    List<Customer> findByCustomerTypeOrderByNameAsc(CustomerType type);

    /** Locks the sender while a payment is allocated. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.id = :id")
    Optional<Customer> lockById(@Param("id") Long id);
}
