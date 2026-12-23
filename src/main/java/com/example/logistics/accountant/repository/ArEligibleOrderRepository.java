package com.example.logistics.accountant.repository;

import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.BillingCycle;
import com.example.logistics.entities.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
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
    List<UnbilledSenderRow> findUnbilledSenders(@Param("statuses") List<OrderStatus> statuses);
}

