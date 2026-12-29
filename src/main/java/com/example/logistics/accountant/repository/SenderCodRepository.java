package com.example.logistics.accountant.repository;

import com.example.logistics.accountant.dto.CashFlowFilter;
import com.example.logistics.accountant.dto.CodStage;
import com.example.logistics.accountant.dto.TransactionKind;
import com.example.logistics.entities.ReconciliationStatement;
import com.example.logistics.entities.StatementLine;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.entities.enums.StatementLineType;
import com.example.logistics.entities.enums.StatementStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Dòng tiền của Sender (ACC-3, ACC-4): chỉ đọc, luôn lọc theo khách hàng, không lộ bảng kê nháp. */
public interface SenderCodRepository extends Repository<ReconciliationStatement, Long> {
    interface StageTotal {
        CodStage getStage();
        long getOrders();
        BigDecimal getAmount();
    }

    interface CashFlowRow {
        String getWaybillNo();
        String getRecipient();
        ServiceType getService();
        OrderStatus getStatus();
        LocalDate getPickupDate();
        LocalDate getDoneOn();
        BigDecimal getCodAmount();
        /** null khi đơn chưa giao xong. */
        BigDecimal getCollected();
        BigDecimal getBaseFee();
        BigDecimal getSurcharge();
        BigDecimal getDiscount();
        BigDecimal getFee();
        /** null khi đơn chưa kết thúc. */
        BigDecimal getNet();
        boolean getReceiverPays();
        CodStage getStage();
        Long getStatementId();
        Long getInvoiceId();
        String getInvoiceNo();
    }

    interface CashFlowTotal {
        long getOrders();
        BigDecimal getCollected();
        BigDecimal getFee();
        BigDecimal getNet();
    }

    interface Transaction {
        TransactionKind getKind();
        String getItem();
        LocalDate getOccurredOn();
        BigDecimal getAmount();
        String getWaybillNo();
        String getTransferRef();
        Long getStatementId();
        StatementStatus getStatus();

        default String getLabel() {
            return getKind() == TransactionKind.PAYOUT ? "Transfer to your bank account"
                    : StatementLineType.valueOf(getItem()).getLabel();
        }
    }

    interface KindTotal {
        TransactionKind getKind();
        BigDecimal getAmount();
    }

    // đơn đã giao mà chưa có cod_collection (dữ liệu mẫu cũ) được tính là shipper còn giữ tiền
    String ORDERS = """
            from (select o.*, x.collected, x.collected - x.sender_fee as net from (
                  select o.id, o.waybill_no, o.recipient_name, cast(o.service_type as text) as service,
                         cast(o.status as text) as status, o.pickup_date, h.done_on, o.cod_amount,
                         o.shipping_fee, o.surcharge_total, o.discount_amount, o.total_fee,
                         o.fee_settlement = 'RECEIVER_PAY' as receiver_pays,
                         s.id as statement_id, i.id as invoice_id, i.invoice_no,
                         case when o.status <> 'DELIVERED' or o.cod_amount = 0 then null
                              when s.status = 'PAID' then 'PAID_OUT'
                              when s.id is not null then 'IN_STATEMENT'
                              when o.held_from_recon or c.status = 'DISPUTED' then 'ON_HOLD'
                              when c.status = 'REMITTED' then 'RECEIVED'
                              else 'WITH_COURIER' end as stage,
                         c.collected_amount
                  from shipment_order o
                  left join cod_collection c on c.order_id = o.id
                  left join lateral (
                      select cast(max(changed_at) at time zone 'Asia/Ho_Chi_Minh' as date) as done_on
                      from order_status_history
                      where order_id = o.id and to_status = o.status and o.status in ('DELIVERED', 'RETURNED')) h on true
                  left join lateral (
                      select st.id, st.status from statement_line l
                      join reconciliation_statement st on st.id = l.statement_id
                      where l.order_id = o.id and l.line_type = 'COD' and st.status <> 'DRAFT'
                      order by st.id desc limit 1) s on true
                  left join lateral (
                      select inv.id, inv.invoice_no from invoice_line il join invoice inv on inv.id = il.invoice_id
                      where il.order_id = o.id and inv.status not in ('DRAFT', 'VOID') limit 1) i on true
                  where o.customer_id = :customerId
                    and o.status not in ('DRAFT', 'PENDING', 'REJECTED', 'CANCELLED')) o
              cross join lateral (
                  select case o.status when 'DELIVERED' then coalesce(o.collected_amount, o.cod_amount)
                                       when 'RETURNED' then 0 end as collected,
                         case when o.receiver_pays then 0 else o.total_fee end as sender_fee) x) t
            """;

    String MATCHING = """
             where (:#{#f.waybill()} = '' or position(lower(cast(:#{#f.waybill()} as text)) in lower(t.waybill_no)) > 0)
               and (:#{#f.service()} = '' or t.service = :#{#f.service()})
               and (:#{#f.orderStatus()} = '' or t.status = :#{#f.orderStatus()})
               and (:#{#f.stage()} = '' or t.stage = :#{#f.stage()})
               and t.pickup_date between :#{#f.pickupFrom()} and :#{#f.pickupTo()}
               and (:#{#f.anyDone()} or t.done_on between :#{#f.doneFrom()} and :#{#f.doneTo()})
            """;

    @Query(nativeQuery = true, value = "select t.stage as \"stage\", count(*) as \"orders\", sum(t.collected) as \"amount\" "
            + ORDERS + " where t.stage is not null group by t.stage")
    List<StageTotal> totals(@Param("customerId") Long customerId);

    @Query(nativeQuery = true, value = """
            select t.waybill_no as "waybillNo", t.recipient_name as "recipient", t.service as "service",
                   t.status as "status", t.pickup_date as "pickupDate", t.done_on as "doneOn",
                   t.cod_amount as "codAmount", t.shipping_fee as "baseFee", t.surcharge_total as "surcharge",
                   t.discount_amount as "discount", t.total_fee as "fee", t.net as "net",
                   t.receiver_pays as "receiverPays", t.stage as "stage", t.statement_id as "statementId",
                   t.invoice_id as "invoiceId", t.invoice_no as "invoiceNo",
                   t.collected as "collected"
            """ + ORDERS + MATCHING + " order by t.id desc",
            countQuery = "select count(*) " + ORDERS + MATCHING)
    Page<CashFlowRow> cashFlow(@Param("customerId") Long customerId, @Param("f") CashFlowFilter.Bound filter, Pageable page);

    /** Chỉ cộng tiền của đơn đã giao hoặc đã hoàn, đơn đang đi chưa có số cuối cùng. */
    @Query(nativeQuery = true, value = """
            select count(*) as "orders", coalesce(sum(t.net), 0) as "net",
                   coalesce(sum(t.total_fee) filter (where t.net is not null and not t.receiver_pays), 0) as "fee",
                   coalesce(sum(t.collected), 0) as "collected"
            """ + ORDERS + MATCHING)
    CashFlowTotal cashFlowTotal(@Param("customerId") Long customerId, @Param("f") CashFlowFilter.Bound filter);

    // dòng điều chỉnh và chuyển kỳ không gắn đơn nên phải left join, thiếu thì cộng không ra số thực trả
    // dòng bảng kê là tiền vào/ra số dư, bảng kê đã chuyển khoản sinh thêm một giao dịch trả tiền
    String TRANSACTIONS = """
            from (select l.id, cast(coalesce(s.sent_at, s.closed_at, s.paid_at) at time zone 'Asia/Ho_Chi_Minh' as date) as occurred_on,
                         case when l.line_type = 'COD' then 'COD'
                              when l.line_type in ('DELIVERY_FEE', 'RETURN_FEE', 'SHIPPING_FEE', 'SURCHARGE', 'DISCOUNT') then 'FEE'
                              else 'ADJUSTMENT' end as kind,
                         cast(l.line_type as text) as item, l.amount, o.waybill_no, s.transfer_ref, s.id as statement_id,
                         cast(s.status as text) as status
                  from statement_line l
                  join reconciliation_statement s on s.id = l.statement_id
                  left join shipment_order o on o.id = l.order_id
                  where s.customer_id = :customerId and s.status <> 'DRAFT'
                  union all
                  select s.id, cast(s.paid_at at time zone 'Asia/Ho_Chi_Minh' as date), 'PAYOUT', 'PAYOUT', -s.net_payable,
                         null, s.transfer_ref, s.id, cast(s.status as text)
                  from reconciliation_statement s where s.customer_id = :customerId and s.status = 'PAID') t
            where t.occurred_on between :from and :to
            """;
    String SELECTED = """
             and (:kind = '' or t.kind = :kind)
             and (:q = '' or position(lower(cast(:q as text)) in lower(coalesce(t.waybill_no, '') || ' ' || coalesce(t.transfer_ref, ''))) > 0)
            """;

    @Query(nativeQuery = true, value = """
            select t.kind as "kind", t.item as "item", t.occurred_on as "occurredOn", t.amount as "amount",
                   t.waybill_no as "waybillNo", t.transfer_ref as "transferRef", t.statement_id as "statementId",
                   t.status as "status"
            """ + TRANSACTIONS + SELECTED + " order by t.occurred_on desc, t.statement_id desc, t.waybill_no nulls first, t.id",
            countQuery = "select count(*) " + TRANSACTIONS + SELECTED)
    Page<Transaction> transactions(@Param("customerId") Long customerId, @Param("from") LocalDate from, @Param("to") LocalDate to,
                                   @Param("kind") String kind, @Param("q") String q, Pageable page);

    @Query(nativeQuery = true, value = "select t.kind as \"kind\", sum(t.amount) as \"amount\" " + TRANSACTIONS + " group by t.kind")
    List<KindTotal> transactionTotals(@Param("customerId") Long customerId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Tiền trong các kỳ đã gửi cho Sender mà chưa chuyển khoản. */
    @Query("select coalesce(sum(s.netPayable), 0) from ReconciliationStatement s where s.customer.id = :customerId and s.status in :unpaid")
    BigDecimal balance(@Param("customerId") Long customerId, @Param("unpaid") List<StatementStatus> unpaid);

    // shortcut: hiện mọi kỳ trên một trang, phân trang khi khách có trên 100 kỳ
    @EntityGraph(attributePaths = "bankAccount")
    List<ReconciliationStatement> findByCustomerIdAndStatusNotOrderByPeriodToDescIdDesc(Long customerId, StatementStatus draft);

    @EntityGraph(attributePaths = {"bankAccount", "contract"})
    Optional<ReconciliationStatement> findByIdAndCustomerIdAndStatusNot(Long id, Long customerId, StatementStatus draft);

    @Query(value = "select l from StatementLine l left join fetch l.order o where l.statement.id = :statementId order by o.id nulls last, l.id",
            countQuery = "select count(l) from StatementLine l where l.statement.id = :statementId")
    Page<StatementLine> lines(@Param("statementId") Long statementId, Pageable page);
}
