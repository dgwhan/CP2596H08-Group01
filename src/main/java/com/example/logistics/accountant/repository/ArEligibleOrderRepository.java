package com.example.logistics.accountant.repository;

import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.BillingCycle;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ArEligibleOrderRepository extends JpaRepository<ShipmentOrder, Long> {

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

    interface BillableRow {
        Long getOrderId();
        String getWaybillNo();
        String getCompletedOn();
        BigDecimal getShippingFee();
        BigDecimal getSurchargeTotal();
        BigDecimal getDiscountAmount();
        BigDecimal getTotalFee();
    }

    @Query(nativeQuery = true, value = """
            select o.id as "orderId", o.waybill_no as "waybillNo",
                   to_char(h.done_at at time zone 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD') as "completedOn",
                   coalesce(o.shipping_fee, 0) as "shippingFee",
                   coalesce(o.surcharge_total, 0) as "surchargeTotal",
                   coalesce(o.discount_amount, 0) as "discountAmount",
                   o.total_fee as "totalFee"
            from shipment_order o
            join customer c on c.id = o.customer_id
            join contract k on k.id = o.contract_id and k.customer_id = o.customer_id
            left join lateral (select max(changed_at) as done_at from order_status_history
                               where order_id = o.id and to_status = o.status) h on true
            where o.customer_id = :customerId and o.contract_id = :contractId
              and c.customer_type = 'BUSINESS' and o.fee_settlement = 'SENDER_PAY'
              and o.cod_amount = 0 and o.total_fee > 0
              and o.status in ('DELIVERED', 'RETURNED')
              and not exists (select 1 from invoice_line il where il.order_id = o.id)
              and (h.done_at is null or cast(h.done_at at time zone 'Asia/Ho_Chi_Minh' as date) <= :periodTo)
            order by 3, o.id
            """)
    List<BillableRow> findBillable(@Param("customerId") Long customerId,
                                   @Param("contractId") Long contractId,
                                   @Param("periodTo") LocalDate periodTo);

    @Query("""
            select count(o.id) from ShipmentOrder o
            where o.customer.id = :customerId and o.contract is not null
              and o.contract.customer.id = o.customer.id
              and o.customer.customerType = :customerType
              and o.feeSettlement = :feeSettlement
              and o.codAmount = 0 and o.totalFee > 0 and o.status in :statuses
              and not exists (select 1 from InvoiceLine il where il.order.id = o.id)
            """)
    long countUnbilled(@Param("customerId") Long customerId, @Param("statuses") List<OrderStatus> statuses,
                       @Param("customerType") CustomerType customerType, @Param("feeSettlement") FeeSettlement feeSettlement);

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
              and o.codAmount = 0
              and o.totalFee > 0
              and o.status in :statuses
              and not exists (
                  select 1 from InvoiceLine il where il.order.id = o.id
              )
            group by o.customer.id, o.customer.code, o.customer.name,
                     o.contract.id, o.contract.contractNo,
                     o.contract.billingCycle, o.contract.paymentTermDays
            order by o.customer.name asc
            """)
    List<UnbilledSenderRow> findUnbilledSenders(@Param("statuses") List<OrderStatus> statuses,
            @Param("customerType") CustomerType customerType, @Param("feeSettlement") FeeSettlement feeSettlement);
}

