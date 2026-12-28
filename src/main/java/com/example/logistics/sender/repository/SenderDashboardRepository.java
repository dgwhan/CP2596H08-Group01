package com.example.logistics.sender.repository;

import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.ComplaintStatus;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.StatementLineType;
import com.example.logistics.entities.enums.StatementStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * SND-D: chỉ đọc, mọi truy vấn lọc theo khách hàng. Kỳ là nửa khoảng [from, to).
 * Enum truyền qua tham số: viết thẳng trong JPQL thì Hibernate ép sai tên kiểu enum của Postgres.
 */
public interface SenderDashboardRepository extends Repository<ShipmentOrder, Long> {
    interface DayCount {
        LocalDate getDay();
        String getStatus();
        long getTotal();
    }

    @Query(value = """
            select cast(o.created_at at time zone 'Asia/Ho_Chi_Minh' as date) as "day",
                   cast(o.status as text) as "status", count(*) as "total"
            from shipment_order o
            where o.customer_id = :customerId and o.created_at >= :from and o.created_at < :to
            group by 1, 2
            """, nativeQuery = true)
    List<DayCount> countByDayAndStatus(@Param("customerId") Long customerId, @Param("from") Instant from,
                                       @Param("to") Instant to);

    @Query("""
            select count(distinct c.order.id) from Complaint c
            where c.order.customer.id = :customerId and c.status = :open
              and c.order.createdAt >= :from and c.order.createdAt < :to
            """)
    long countInComplaint(@Param("customerId") Long customerId, @Param("open") ComplaintStatus open,
                          @Param("from") Instant from, @Param("to") Instant to);

    /** COD của đơn đã giao, chưa nằm trong kỳ đối soát nào đã chuyển khoản. */
    @Query("""
            select coalesce(sum(o.codAmount), 0) from ShipmentOrder o
            where o.customer.id = :customerId and o.status = :delivered
              and not exists (select 1 from StatementLine l where l.order = o
                  and l.lineType = :cod
                  and l.statement.status = :paid)
            """)
    BigDecimal codToBePaid(@Param("customerId") Long customerId, @Param("delivered") OrderStatus delivered,
                           @Param("cod") StatementLineType cod, @Param("paid") StatementStatus paid);

    @Query("""
            select coalesce(sum(l.amount), 0) from StatementLine l
            where l.statement.customer.id = :customerId
              and l.lineType = :cod
              and l.statement.status = :paid
              and l.statement.paidAt >= :from and l.statement.paidAt < :to
            """)
    BigDecimal codPaid(@Param("customerId") Long customerId, @Param("cod") StatementLineType cod,
                       @Param("paid") StatementStatus paid, @Param("from") Instant from, @Param("to") Instant to);

    /** Đơn giao thất bại mà Sender chưa yêu cầu gì sau lần giao gần nhất. */
    @Query("""
            select count(o) from ShipmentOrder o where o.customer.id = :customerId and o.status = :failed
              and not exists (select 1 from OrderChangeRequest r where r.order = o and cast(r.status as string) in ('PENDING', 'APPROVED')
                  and not exists (select 1 from DeliveryAttempt a where a.order = o and a.attemptedAt > r.createdAt))
            """)
    long countFailedToAnswer(@Param("customerId") Long customerId, @Param("failed") OrderStatus failed);

    @EntityGraph(attributePaths = "deliveryWard.province")
    @Query("""
            select o from ShipmentOrder o
            where o.customer.id = :customerId and o.createdAt >= :from and o.createdAt < :to
            order by o.id desc
            """)
    Page<ShipmentOrder> orders(@Param("customerId") Long customerId, @Param("from") Instant from,
                               @Param("to") Instant to, Pageable page);
}
