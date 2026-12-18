package com.example.logistics.pricing.repository;

import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.enums.PriceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PriceTableRepository extends JpaRepository<PriceTable, Long> {
    List<PriceTable> findAllByOrderByEffectiveFromDescIdDesc();

    boolean existsByCodeIgnoreCase(String code);

    List<PriceTable> findByStatus(PriceStatus status);

    /** Bảng giá công khai đang hiệu lực vào ngày {@code day}. */
    @Query("""
            select t from PriceTable t
            where t.isPublic = true and t.status = :status and t.effectiveFrom <= :day
              and (t.effectiveTo is null or t.effectiveTo >= :day)
            order by t.effectiveFrom desc, t.id desc
            limit 1
            """)
    Optional<PriceTable> findPublic(@Param("status") PriceStatus status, @Param("day") LocalDate day);
}