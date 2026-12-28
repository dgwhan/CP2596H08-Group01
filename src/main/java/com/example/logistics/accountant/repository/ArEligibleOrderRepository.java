package com.example.logistics.accountant.repository;

import com.example.logistics.accountant.dto.BillableFilter;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.BillingCycle;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

/**
 * Provides billable orders and unbilled customer summaries for accounts receivable.
 */
public interface ArEligibleOrderRepository extends JpaRepository<ShipmentOrder, Long> {

    /** Projection of an unbilled customer and contract. */
    interface UnbilledSenderRow {
        Long getCustomerId();
        String getCustomerCode();
        String getCustomerName();
        Long getContractId();
        String getContractNo();
        BillingCycle getBillingCycle();
        Short getPaymentTermDays();
        Long getOrderCount();
        BigDecimal getTotalAmount();
    }

    /** Projection of an order eligible for billing. */
    interface BillableRow {
        Long getOrderId();
        String getWaybillNo();
        String getCompletedOn();
        BigDecimal getShippingFee();
        BigDecimal getSurchargeTotal();
        BigDecimal getDiscountAmount();
        BigDecimal getTotalFee();
    }

    /** Aggregate values for the complete billing scope. */
    interface BillableSummary {
        Long getOrderCount();
        Long getMissingHistoryCount();
        BigDecimal getPriorTotal();
        BigDecimal getTotal();
    }

    String BILLABLE_FROM = """
            from shipment_order o
            join customer c on c.id = o.customer_id
            join contract k on k.id = o.contract_id and k.customer_id = o.customer_id
            left join lateral (select max(changed_at) as done_at from order_status_history
                               where order_id = o.id and to_status = o.status) h on true
            where o.customer_id = :#{#filter.customerId()}
              and o.contract_id = :#{#filter.contractId()}
              and c.customer_type = 'BUSINESS' and o.fee_settlement = 'SENDER_PAY'
              and o.cod_amount = 0 and o.total_fee > 0
              and o.status in ('DELIVERED', 'RETURNED')
              and not exists (select 1 from invoice_line il where il.order_id = o.id)
              and (h.done_at is null or cast(h.done_at at time zone 'Asia/Ho_Chi_Minh' as date)
                   <= :#{#filter.periodTo()})
            """;

    String BILLABLE_SELECT = """
            select o.id as "orderId", o.waybill_no as "waybillNo",
                   to_char(h.done_at at time zone 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD') as "completedOn",
                   coalesce(o.shipping_fee, 0) as "shippingFee",
                   coalesce(o.surcharge_total, 0) as "surchargeTotal",
                   coalesce(o.discount_amount, 0) as "discountAmount",
                   o.total_fee as "totalFee"
            """;

    String BILLABLE_FILTER = """
            and (:#{#filter.query()} = ''
                 or position(lower(cast(:#{#filter.query()} as text)) in lower(o.waybill_no)) > 0)
            and (not :#{#filter.isPriorOnly()}
                 or cast(h.done_at at time zone 'Asia/Ho_Chi_Minh' as date) < :#{#filter.periodFrom()})
            """;

    /**
     * Finds all orders in the billing scope for invoice issuance.
     *
     * @param filter billing scope, without search restrictions
     * @return orders ordered by completion date and ID
     */
    @Query(nativeQuery = true, value = BILLABLE_SELECT + BILLABLE_FROM + " order by 3, o.id")
    List<BillableRow> findBillable(@Param("filter") BillableFilter filter);

    /**
     * Calculates totals for the full billing scope, ignoring search restrictions.
     *
     * @param filter billing scope
     * @return order counts and monetary totals
     */
    @Query(nativeQuery = true, value = """
            select count(*) as "orderCount",
                   count(*) filter (where h.done_at is null) as "missingHistoryCount",
                   coalesce(sum(o.total_fee) filter
                     (where cast(h.done_at at time zone 'Asia/Ho_Chi_Minh' as date)
                      < :#{#filter.periodFrom()}), 0) as "priorTotal",
                   coalesce(sum(o.total_fee), 0) as "total"
            """ + BILLABLE_FROM)
    BillableSummary billableSummary(@Param("filter") BillableFilter filter);

    /**
     * Finds a page of billable orders matching the search restrictions.
     *
     * @param filter billing scope and search restrictions
     * @param pageable page and size
     * @return matching orders
     */
    @Query(nativeQuery = true, value = BILLABLE_SELECT + BILLABLE_FROM + BILLABLE_FILTER + " order by 3, o.id",
            countQuery = "select count(*) " + BILLABLE_FROM + BILLABLE_FILTER)
    Page<BillableRow> findBillablePage(@Param("filter") BillableFilter filter, Pageable pageable);

    /**
     * Counts unbilled orders matching the supplied business criteria.
     *
     * @param customerId customer being billed
     * @param statuses completed order statuses
     * @param customerType customer category
     * @param feeSettlement fee payer
     * @return number of matching orders
     */
    @Query("""
            select count(o.id) from ShipmentOrder o
            where o.customer.id = :customerId and o.contract is not null
              and o.contract.customer.id = o.customer.id
              and o.customer.customerType = :customerType
              and o.feeSettlement = :feeSettlement
              and o.codAmount = 0 and o.totalFee > 0 and o.status in :statuses
              and not exists (select 1 from InvoiceLine il where il.order.id = o.id)
            """)
    long countUnbilled(@Param("customerId") Long customerId,
                       @Param("statuses") List<OrderStatus> statuses,
                       @Param("customerType") CustomerType customerType,
                       @Param("feeSettlement") FeeSettlement feeSettlement);

    /** Total fees of a customer's completed orders that are not on an invoice yet. */
    @Query("""
            select coalesce(sum(o.totalFee), 0) from ShipmentOrder o
            where o.customer.id = :customerId and o.contract is not null
              and o.contract.customer.id = o.customer.id
              and o.feeSettlement = :feeSettlement
              and o.codAmount = 0 and o.totalFee > 0 and o.status in :statuses
              and not exists (select 1 from InvoiceLine il where il.order.id = o.id)
            """)
    BigDecimal sumUnbilled(@Param("customerId") Long customerId, @Param("statuses") List<OrderStatus> statuses,
                           @Param("feeSettlement") FeeSettlement feeSettlement);

    /**
     * Groups unbilled orders by customer and contract.
     *
     * @param statuses completed order statuses
     * @param customerType customer category
     * @param feeSettlement fee payer
     * @return customer and contract summaries
     */
    @Query("""
            select o.customer.id as customerId,
                   o.customer.code as customerCode,
                   o.customer.name as customerName,
                   o.contract.id as contractId,
                   o.contract.contractNo as contractNo,
                   o.contract.billingCycle as billingCycle,
                   o.contract.paymentTermDays as paymentTermDays,
                   count(o.id) as orderCount,
                   coalesce(sum(o.totalFee), 0) as totalAmount
            from ShipmentOrder o
            where o.contract is not null
              and o.contract.customer.id = o.customer.id
              and o.customer.customerType = :customerType
              and o.feeSettlement = :feeSettlement
              and o.codAmount = 0 and o.totalFee > 0 and o.status in :statuses
              and not exists (select 1 from InvoiceLine il where il.order.id = o.id)
            group by o.customer.id, o.customer.code, o.customer.name,
                     o.contract.id, o.contract.contractNo,
                     o.contract.billingCycle, o.contract.paymentTermDays
            order by o.customer.name asc
            """)
    List<UnbilledSenderRow> findUnbilledSenders(@Param("statuses") List<OrderStatus> statuses,
                                               @Param("customerType") CustomerType customerType,
                                               @Param("feeSettlement") FeeSettlement feeSettlement);
}

