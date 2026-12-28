package com.example.logistics.accountant.repository;

import com.example.logistics.entities.CodRemittance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface CodRemittanceRepository extends JpaRepository<CodRemittance, Long> {
    @Query(value = "select nextval('app_id_seq')", nativeQuery = true)
    Long nextId();

    @EntityGraph(attributePaths = "staff")
    @Query("select r from CodRemittance r where r.id = :id")
    Optional<CodRemittance> findDetailsById(@Param("id") Long id);

    @EntityGraph(attributePaths = "staff")
    @Query(value = "select r from CodRemittance r join r.staff s where (:keyword = '' "
            + "or lower(r.remittanceNo) like lower(concat('%', :keyword, '%')) "
            + "or lower(coalesce(s.employeeCode, '')) like lower(concat('%', :keyword, '%')) "
            + "or lower(coalesce(s.fullName, '')) like lower(concat('%', :keyword, '%'))) "
            + "order by r.receivedAt desc, r.id desc",
            countQuery = "select count(r.id) from CodRemittance r join r.staff s where (:keyword = '' "
                    + "or lower(r.remittanceNo) like lower(concat('%', :keyword, '%')) "
                    + "or lower(coalesce(s.employeeCode, '')) like lower(concat('%', :keyword, '%')) "
                    + "or lower(coalesce(s.fullName, '')) like lower(concat('%', :keyword, '%')))")
    Page<CodRemittance> search(@Param("keyword") String keyword, Pageable pageable);
}
