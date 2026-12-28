package com.example.logistics.accountant.repository;

import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.ContractStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContractRepository extends JpaRepository<Contract, Long> {
    @Query("""
            select distinct customer from Contract c join c.customer customer
            where c.status = :status
              and (:query = '' or lower(customer.code) like lower(concat('%', :query, '%'))
                   or lower(customer.name) like lower(concat('%', :query, '%')))
            order by customer.name, customer.id
            """)
    List<Customer> findSenderCustomersWithActiveContract(@Param("status") ContractStatus status,
                                                         @Param("query") String query,
                                                         Pageable pageable);

    @EntityGraph(attributePaths = "customer")
    List<Contract> findByCustomerIdAndStatusOrderByContractNo(Long customerId, ContractStatus status);

    @EntityGraph(attributePaths = "customer")
    Optional<Contract> findWithCustomerById(Long id);

    @EntityGraph(attributePaths = "customer")
    @Query("""
            select c from Contract c join fetch c.customer
            where c.status = :status and c.startDate <= :startDate
            order by c.customer.id, c.id
            """)
    List<Contract> findStartedByStatus(@Param("status") ContractStatus status,
                                       @Param("startDate") LocalDate startDate);
}
