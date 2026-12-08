package com.example.logistics.sender.repository;

import com.example.logistics.entities.SenderAccount;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SenderAccountRepository extends JpaRepository<SenderAccount, Long> {
    Optional<SenderAccount> findByCustomerId(Long customerId);

    @EntityGraph(attributePaths = {"customer", "contract", "contract.priceTable", "bankAccount"})
    @Query("select s from SenderAccount s, UserAccount u "
            + "where u.customer = s.customer and lower(u.email) = lower(:email)")
    Optional<SenderAccount> findByLoginEmail(@Param("email") String email);
}
