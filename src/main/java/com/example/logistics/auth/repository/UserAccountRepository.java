package com.example.logistics.auth.repository;

import com.example.logistics.entities.UserAccount;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    @EntityGraph(attributePaths = "role")
    Optional<UserAccount> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = "customer")
    Optional<UserAccount> findByVerifyTokenHash(String hash);

    Optional<UserAccount> findByCustomerId(Long customerId);
}
