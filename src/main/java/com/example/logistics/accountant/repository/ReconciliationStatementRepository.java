package com.example.logistics.accountant.repository;

import com.example.logistics.entities.ReconciliationStatement;
import com.example.logistics.entities.enums.StatementStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReconciliationStatementRepository extends JpaRepository<ReconciliationStatement, Long> {
    boolean existsByCustomerIdAndStatus(Long customerId, StatementStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ReconciliationStatement s where s.id = :id")
    Optional<ReconciliationStatement> findWithLockById(@Param("id") Long id);

    @Query("""
            select count(s.id) from ReconciliationStatement s
            where s.customer.id = :customerId
              and s.periodFrom <= :periodTo
              and s.periodTo >= :periodFrom
            """)
    long countOverlapping(@Param("customerId") Long customerId, @Param("periodFrom") LocalDate periodFrom,
                     @Param("periodTo") LocalDate periodTo);

    @EntityGraph(attributePaths = {"customer", "contract"})
    @Query(value = """
            select s from ReconciliationStatement s join s.customer c
            where (:keyword = ''
                or lower(c.code) like lower(concat('%', :keyword, '%'))
                or lower(c.name) like lower(concat('%', :keyword, '%'))
                or lower(concat('DS-', cast(s.id as string))) like lower(concat('%', :keyword, '%')))
              and (:status = '' or cast(s.status as string) = :status)
              and s.periodFrom >= :fromDate
            order by s.periodFrom desc, s.id desc
            """,
            countQuery = """
            select count(s.id) from ReconciliationStatement s join s.customer c
            where (:keyword = ''
                or lower(c.code) like lower(concat('%', :keyword, '%'))
                or lower(c.name) like lower(concat('%', :keyword, '%'))
                or lower(concat('DS-', cast(s.id as string))) like lower(concat('%', :keyword, '%')))
              and (:status = '' or cast(s.status as string) = :status)
              and s.periodFrom >= :fromDate
            """)
    Page<ReconciliationStatement> search(@Param("keyword") String keyword, @Param("status") String status,
                                         @Param("fromDate") LocalDate fromDate, Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "contract", "bankAccount"})
    @Query("select s from ReconciliationStatement s where s.id = :id")
    Optional<ReconciliationStatement> findDetailsById(@Param("id") Long id);

    @Query("""
            select s from ReconciliationStatement s
            where s.customer.id = :customerId
              and s.status in :statuses
              and s.periodTo < :before
            order by s.periodTo desc, s.id desc
            """)
    List<ReconciliationStatement> findPreviousClosed(
            @Param("customerId") Long customerId, @Param("statuses") List<StatementStatus> statuses,
            @Param("before") LocalDate before, Pageable pageable);

    @Query("""
            select s from ReconciliationStatement s
            where s.contract.id = :contractId and s.status in :statuses
            order by s.periodTo desc, s.id desc
            """)
    List<ReconciliationStatement> findLatestForContract(@Param("contractId") Long contractId,
            @Param("statuses") List<StatementStatus> statuses, Pageable pageable);
}
