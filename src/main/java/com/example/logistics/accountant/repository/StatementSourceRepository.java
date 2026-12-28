package com.example.logistics.accountant.repository;

import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.FeeLineType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.StatementLineType;
import com.example.logistics.entities.enums.StatementStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;

public interface StatementSourceRepository extends JpaRepository<ShipmentOrder, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ShipmentOrder o where o.id = :orderId")
    java.util.Optional<ShipmentOrder> lockOrderById(@Param("orderId") Long orderId);

    @Query("""
            select count(o.id) > 0 from ShipmentOrder o
            where o.id = :orderId and o.customer.id = :customerId and o.contract.id = :contractId
              and (exists (select c.id from CodCollection c where c.order = o
                           and c.collectedAt >= :from and c.collectedAt < :cutoff)
                   or exists (select h.id from OrderStatusHistory h where h.order = o
                              and h.toStatus = :returned and h.changedAt >= :from and h.changedAt < :cutoff))
            """)
    boolean belongsToStatementPeriod(@Param("orderId") Long orderId, @Param("customerId") Long customerId,
                                     @Param("contractId") Long contractId, @Param("from") Instant from,
                                     @Param("cutoff") Instant cutoff, @Param("returned") OrderStatus returned);

    @Query("""
            select distinct o from ShipmentOrder o
            where o.customer.id = :customerId and o.contract.id = :contractId and o.holdFromRecon = true
              and (exists (select c.id from CodCollection c where c.order = o
                           and c.collectedAt >= :from and c.collectedAt < :cutoff)
                   or exists (select h.id from OrderStatusHistory h where h.order = o
                              and h.toStatus = :returned and h.changedAt >= :from and h.changedAt < :cutoff))
            order by o.waybillNo
            """)
    List<ShipmentOrder> findHeldForStatementPeriod(@Param("customerId") Long customerId,
            @Param("contractId") Long contractId, @Param("from") Instant from, @Param("cutoff") Instant cutoff,
            @Param("returned") OrderStatus returned);

    @Query("""
            select distinct o from ShipmentOrder o
            where o.customer.id = :customerId
              and o.contract.id = :contractId
              and o.codAmount > 0
              and o.holdFromRecon = false
              and (o.feeSettlement is null or o.feeSettlement <> :codSettled)
              and exists (
                  select h.id from OrderStatusHistory h
                  where h.order = o and h.toStatus = :returned
                    and h.changedAt >= :from and h.changedAt < :cutoff
              )
              and exists (
                  select f.id from OrderFeeLine f where f.order = o and f.lineType = :returnType
              )
              and not exists (
                  select l.id from StatementLine l
                  where l.order = o
                    and l.lineType in (:deliveryFee, :returnFee)
                    and l.statement.status in :closedStatuses
              )
            order by o.id
            """)
    List<ShipmentOrder> findStatementEligibleReturns(@Param("customerId") Long customerId,
            @Param("contractId") Long contractId, @Param("from") Instant from, @Param("cutoff") Instant cutoff,
            @Param("returned") OrderStatus returned, @Param("codSettled") FeeSettlement codSettled,
            @Param("returnType") FeeLineType returnType, @Param("deliveryFee") StatementLineType deliveryFee,
            @Param("returnFee") StatementLineType returnFee, @Param("closedStatuses") List<StatementStatus> closedStatuses);
}
