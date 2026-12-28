package com.example.logistics.accountant.repository;

import com.example.logistics.entities.Invoice;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Queries historical balances for one sender without materializing invoice histories. */
public interface ArAgingDetailRepository extends Repository<Invoice, Long> {
    String BALANCES = """
            with candidates as (
                select i.id, i.invoice_no, i.issue_date, i.total_amount,
                       cast(:asOf as date) - i.issue_date as age
                from invoice i
                where i.customer_id = :customerId and i.issue_date <= :asOf
                  and cast(i.status as text) not in ('DRAFT', 'VOID')
                  and (:query = '' or position(lower(:query) in lower(i.invoice_no)) > 0)
            ), paid as (
                select a.invoice_id, sum(a.amount) as amount
                from payment_allocation a join payment p on p.id = a.payment_id
                join candidates c on c.id = a.invoice_id
                where p.paid_at < ((cast(:asOf as date) + 1)::timestamp at time zone 'Asia/Ho_Chi_Minh')
                group by a.invoice_id
            ), adjusted as (
                select a.invoice_id, sum(case when cast(a.direction as text) = 'INCREASE'
                       then a.amount else -a.amount end) as amount
                from adjustment_note a join candidates c on c.id = a.invoice_id
                where cast(a.status as text) = 'APPROVED'
                  and a.created_at < ((cast(:asOf as date) + 1)::timestamp at time zone 'Asia/Ho_Chi_Minh')
                group by a.invoice_id
            ), balances as (
                select c.id, c.invoice_no, c.issue_date, c.age,
                       greatest(c.total_amount - coalesce(p.amount, 0) + coalesce(a.amount, 0), 0) as balance,
                       case when c.age <= 30 then 1 when c.age <= 60 then 2
                            when c.age <= 90 then 3 else 4 end as bucket
                from candidates c left join paid p on p.invoice_id = c.id
                left join adjusted a on a.invoice_id = c.id
            )
            """;

    interface BucketTotal {
        int getBucket();
        long getCount();
        BigDecimal getAmount();
    }

    interface AgingRow {
        Long getId();
        String getReference();
        LocalDate getIssueDate();
        long getAge();
        int getBucket();
        BigDecimal getBalance();
    }

    /** Aggregates all matching outstanding invoices by age bucket. */
    @Query(value = BALANCES + """
            select bucket as bucket, count(*) as count, sum(balance) as amount
            from balances where balance > 0 group by bucket
            """, nativeQuery = true)
    List<BucketTotal> totals(@Param("customerId") Long customerId, @Param("asOf") LocalDate asOf,
                             @Param("query") String query);

    /** Loads one page of outstanding invoices in stable issue-date order. */
    @Query(value = BALANCES + """
            select id as id, invoice_no as reference, issue_date as "issueDate", age as age,
                   bucket as bucket, balance as balance from balances
            where balance > 0 and (:bucket = 0 or bucket = :bucket)
            order by issue_date, id
            """, nativeQuery = true)
    List<AgingRow> page(@Param("customerId") Long customerId, @Param("asOf") LocalDate asOf,
                        @Param("query") String query, @Param("bucket") int bucket, Pageable pageable);
}
