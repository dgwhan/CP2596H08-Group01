package com.example.logistics.accountant.repository;

import com.example.logistics.entities.StatementLine;
import com.example.logistics.entities.enums.StatementLineType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;

public interface StatementLineRepository extends JpaRepository<StatementLine, Long> {
    @EntityGraph(attributePaths = {"order", "codCollection"})
    java.util.List<StatementLine> findByStatementIdOrderById(Long statementId);

    @Query("select count(l.id) > 0 from StatementLine l where l.statement.id = :statementId and l.order.id = :orderId")
    boolean existsForStatementAndOrder(@Param("statementId") Long statementId, @Param("orderId") Long orderId);

    @Modifying
    @Query("delete from StatementLine l where l.statement.id = :statementId and l.order.id = :orderId")
    int deleteForStatementAndOrder(@Param("statementId") Long statementId, @Param("orderId") Long orderId);

    @Modifying
    @Query("delete from StatementLine l where l.statement.id = :statementId")
    int deleteForStatement(@Param("statementId") Long statementId);

    @Modifying
    @Query("delete from StatementLine l where l.statement.id = :statementId and l.lineType <> :adjustment")
    int deleteRebuildable(@Param("statementId") Long statementId, @Param("adjustment") StatementLineType adjustment);

    @Query("""
            select coalesce(sum(l.amount), 0) from StatementLine l
            where l.statement.id = :statementId and l.lineType = :type
            """)
    BigDecimal sumByType(@Param("statementId") Long statementId, @Param("type") StatementLineType type);

    @Query(value = """
            select l from StatementLine l left join fetch l.order o
            where l.statement.id = :statementId
              and (:waybill = '' or lower(coalesce(o.waybillNo, '')) like lower(concat('%', :waybill, '%')))
              and (:lineType = '' or cast(l.lineType as string) = :lineType)
            order by l.id
            """,
            countQuery = """
            select count(l.id) from StatementLine l left join l.order o
            where l.statement.id = :statementId
              and (:waybill = '' or lower(coalesce(o.waybillNo, '')) like lower(concat('%', :waybill, '%')))
              and (:lineType = '' or cast(l.lineType as string) = :lineType)
            """)
    Page<StatementLine> search(@Param("statementId") Long statementId, @Param("waybill") String waybill,
                               @Param("lineType") String lineType, Pageable pageable);
}
