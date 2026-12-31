package com.example.logistics.sender.repository;

import com.example.logistics.entities.Customer;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
    boolean existsByTaxCodeAndIdNot(String taxCode, Long id);

    @EntityGraph(attributePaths = {"contract", "contract.priceTable", "contract.nextPriceTable",
            "contract.nextConfirmedBy", "bankAccount"})
    @Query("select c from Customer c, UserAccount u where u.customer = c and lower(u.email) = lower(:email)")
    Optional<Customer> findByLoginEmail(@Param("email") String email);
}
