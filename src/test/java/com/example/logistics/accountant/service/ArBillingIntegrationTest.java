package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.ArEligibleOrderRepository;
import com.example.logistics.accountant.dto.BillingPreviewRequest;
import com.example.logistics.accountant.dto.IssueInvoiceRequest;
import com.example.logistics.accountant.dto.RecordPaymentRequest;
import com.example.logistics.accountant.dto.AdjustDebtRequest;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.OrderStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/** Requires a disposable, migrated PostgreSQL database with a seeded business order. */
@SpringBootTest
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
@EnabledIfEnvironmentVariable(named = "ACC3_TEST_DB_URL", matches = ".+")
class ArBillingIntegrationTest {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("ACC3_TEST_DB_URL"));
        properties.add("spring.datasource.username", () -> System.getenv().getOrDefault("ACC3_TEST_DB_USER", "postgres"));
        properties.add("spring.datasource.password", () -> System.getenv().getOrDefault("ACC3_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired ArBillingService billing;
    @Autowired ArEligibleOrderRepository eligibleOrders;
    @Autowired ArInvoiceDetailService invoiceDetails;
    @Autowired ArPaymentService paymentService;
    @Autowired ArAdjustmentService adjustmentService;
    @Autowired ArReceivablesReportService reportService;
    @Autowired ArInvoiceService invoiceService;
    @Autowired JdbcTemplate jdbc;

    @Test
    void concurrentIssueBillsCarriedAndCurrentOrdersOnce() throws Exception {
        Long template = jdbc.queryForObject("""
                select o.id from shipment_order o join customer c on c.id = o.customer_id
                join contract k on k.id = o.contract_id and k.customer_id = c.id
                where c.customer_type = 'BUSINESS' and o.price_table_id is not null
                order by o.id limit 1
                """, Long.class);
        Long customer = jdbc.queryForObject("select customer_id from shipment_order where id = ?", Long.class, template);
        String actor = jdbc.queryForObject("""
                select u.email from user_account u join shipment_order o on o.created_by = u.id where o.id = ?
                """, String.class, template);
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Long contract = jdbc.queryForObject("""
                insert into contract (id, customer_id, contract_no, start_date, status, created_by,
                    contact_email, payment_term_days, billing_cycle, recon_cycle)
                select nextval('app_id_seq'), customer_id, ?, current_date, 'DRAFT', created_by,
                    contact_email, 30, 'MONTHLY', 'MONTHLY'
                from contract where id = (select contract_id from shipment_order where id = ?)
                returning id
                """, Long.class, "TEST-" + suffix, template);
        List<Long> orderIds = new ArrayList<>();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        try {
            for (int i = 0; i < 2; i++) {
                Long id = jdbc.queryForObject("""
                        insert into shipment_order (id, customer_id, contract_id, price_table_id,
                            pickup_ward_id, delivery_ward_id, from_zone_id, to_zone_id, created_by,
                            waybill_no, service_type, status, pickup_contact, pickup_phone, pickup_address_line,
                            pickup_date, recipient_name, recipient_phone, delivery_address_line, package_count,
                            actual_weight_kg, chargeable_weight_kg, cod_amount, shipping_fee, surcharge_total,
                            discount_amount, total_fee, fee_settlement)
                        select nextval('app_id_seq'), customer_id, ?, price_table_id,
                            pickup_ward_id, delivery_ward_id, from_zone_id, to_zone_id, created_by,
                            ?, service_type, 'DELIVERED', pickup_contact, pickup_phone, pickup_address_line,
                            pickup_date, recipient_name, recipient_phone, delivery_address_line, package_count,
                            actual_weight_kg, chargeable_weight_kg, 0, 100, 0, 0, 100, 'SENDER_PAY'
                        from shipment_order where id = ? returning id
                        """, Long.class, contract, "T" + suffix + i, template);
                orderIds.add(id);
                LocalDate completed = i == 0 ? today.withDayOfMonth(1).minusDays(1) : today;
                jdbc.update("""
                        insert into order_status_history (id, order_id, to_status, changed_at)
                        values (nextval('app_id_seq'), ?, 'DELIVERED', (?::date + time '12:00') at time zone 'Asia/Ho_Chi_Minh')
                        """, id, completed.toString());
            }
            var preview = billing.preview(customer, contract, today);
            var statuses = List.of(OrderStatus.DELIVERED, OrderStatus.RETURNED);
            assertTrue(eligibleOrders.findUnbilledSenders(statuses, CustomerType.BUSINESS, FeeSettlement.SENDER_PAY)
                    .stream().anyMatch(row -> contract.equals(row.getContractId())));
            assertTrue(eligibleOrders.countUnbilled(customer, statuses, CustomerType.BUSINESS, FeeSettlement.SENDER_PAY) >= 2);
            assertEquals(2, preview.lines().size());
            assertTrue(preview.lines().getFirst().carriedOver());
            assertEquals(0, new BigDecimal("100").compareTo(preview.carriedTotal()));
            assertEquals(0, new BigDecimal("200").compareTo(preview.total()));
            var first = billing.previewPage(new BillingPreviewRequest(customer, contract, today, "", false), PageRequest.of(0, 1));
            var second = billing.previewPage(new BillingPreviewRequest(customer, contract, today, "", false), PageRequest.of(1, 1));
            var prior = billing.previewPage(new BillingPreviewRequest(customer, contract, today, "", true), PageRequest.of(0, 1));
            var searched = billing.previewPage(new BillingPreviewRequest(customer, contract, today, "T" + suffix + "1", false), PageRequest.of(0, 1));
            assertEquals(2, first.orderCount());
            assertEquals(2, first.page().getTotalElements());
            assertNotEquals(first.page().getContent().getFirst().orderId(), second.page().getContent().getFirst().orderId());
            assertEquals(1, prior.page().getTotalElements());
            assertTrue(prior.page().getContent().getFirst().carriedOver());
            assertEquals(1, searched.page().getTotalElements());
            assertEquals(0, preview.total().compareTo(searched.total()));
            assertEquals(0, preview.carriedTotal().compareTo(searched.carriedTotal()));
            assertThrows(ArBillingException.class, () -> billing.preview(customer + 1, contract, today));
            jdbc.update("delete from order_status_history where order_id = ?", orderIds.getFirst());
            assertThrows(ArBillingException.class, () -> billing.preview(customer, contract, today));
            jdbc.update("""
                    insert into order_status_history (id, order_id, to_status, changed_at)
                    values (nextval('app_id_seq'), ?, 'DELIVERED', (?::date + time '12:00') at time zone 'Asia/Ho_Chi_Minh')
                    """, orderIds.getFirst(), today.withDayOfMonth(1).minusDays(1).toString());

            var start = new CountDownLatch(1);
            try (var workers = Executors.newFixedThreadPool(2)) {
                List<Future<Boolean>> results = new ArrayList<>();
                for (int i = 0; i < 2; i++) results.add(workers.submit(() -> {
                    start.await();
                    try {
                        billing.issue(new IssueInvoiceRequest(customer, contract, today, preview.total()), actor);
                        return true;
                    } catch (ArBillingException expected) {
                        return false;
                    }
                }));
                start.countDown();
                assertNotEquals(results.get(0).get(), results.get(1).get());
            }
            assertTrue(billing.preview(customer, contract, today).lines().isEmpty());
            assertEquals(2, jdbc.queryForObject("""
                    select count(*) from invoice_line l join invoice i on i.id = l.invoice_id where i.contract_id = ?
                    """, Integer.class, contract).intValue());
            assertEquals(1, jdbc.queryForObject("""
                    select count(*) from audit_log a join invoice i on i.id = a.entity_id
                    where a.entity_type = 'INVOICE' and a.action = 'ISSUE' and i.contract_id = ?
                    """, Integer.class, contract).intValue());
            Long invoiceId = jdbc.queryForObject("select id from invoice where contract_id = ?", Long.class, contract);
            var detail = invoiceDetails.find(invoiceId).orElseThrow();
            assertEquals(2, detail.lineCount());
            var invoiceLines = invoiceDetails.orderLines(invoiceId, "", PageRequest.of(0, 1));
            assertEquals(2, invoiceLines.getTotalElements());
            assertEquals(1, invoiceLines.getNumberOfElements());
            var matchingLines = invoiceDetails.orderLines(invoiceId, "T" + suffix + "1", PageRequest.of(0, 20));
            assertEquals(1, matchingLines.getTotalElements());
            assertEquals(0, preview.total().compareTo(detail.balance()));
            var partial = new RecordPaymentRequest(customer, invoiceId, new BigDecimal("50"), today,
                    "BANK_TRANSFER", suffix, null);
            paymentService.record(partial, actor);
            assertEquals(InvoiceStatus.PARTIALLY_PAID, invoiceDetails.find(invoiceId).orElseThrow().status());
            var excessive = new RecordPaymentRequest(customer, invoiceId, new BigDecimal("151"), today,
                    "CASH", suffix, null);
            assertThrows(ArBillingException.class, () -> paymentService.record(excessive, actor));
            var remaining = new RecordPaymentRequest(customer, invoiceId, new BigDecimal("150"), today,
                    "CASH", suffix, null);
            paymentService.record(remaining, actor);
            assertEquals(InvoiceStatus.PAID, invoiceDetails.find(invoiceId).orElseThrow().status());
            adjustmentService.apply(new AdjustDebtRequest(invoiceId, AdjustmentDirection.INCREASE,
                    new BigDecimal("50"), "Additional charge", "DOC-" + suffix), actor);
            assertEquals(InvoiceStatus.PARTIALLY_PAID, invoiceDetails.find(invoiceId).orElseThrow().status());
            assertEquals(0, new BigDecimal("50").compareTo(invoiceDetails.find(invoiceId).orElseThrow().balance()));
            assertThrows(ArBillingException.class, () -> adjustmentService.apply(
                    new AdjustDebtRequest(invoiceId, AdjustmentDirection.DECREASE,
                            new BigDecimal("51"), "Correction", "DOC-" + suffix), actor));
            var current = reportService.reconcile(customer, today, today);
            var next = reportService.reconcile(customer, today.plusDays(1), today.plusDays(1));
            assertEquals(0, current.getFirst().closing().compareTo(next.getFirst().opening()));
            assertFalse(reportService.aging(null, today).isEmpty());
            BigDecimal agingTotal = reportService.aging(customer, today).stream()
                    .map(ArReceivablesCalculations.Aging::total).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, invoiceService.getCustomerOutstandingBalance(customer).compareTo(agingTotal));
            var statement = reportService.statement(customer, today, today);
            assertEquals(customer, statement.sender().id());
            assertTrue(statement.lines().stream().anyMatch(line -> invoiceId.equals(line.invoiceId())));
            assertEquals(0, statement.summary().closing().compareTo(statement.lines().getLast().balance()));
        } finally {
            jdbc.update("delete from audit_log where entity_type = 'ADJUSTMENT_NOTE' and entity_id in "
                    + "(select a.id from adjustment_note a join invoice i on i.id = a.invoice_id where i.contract_id = ?)",
                    contract);
            jdbc.update("delete from adjustment_note where invoice_id in "
                    + "(select id from invoice where contract_id = ?)", contract);
            jdbc.update("delete from payment_allocation where payment_id in "
                    + "(select id from payment where reference_no = ?)", suffix);
            jdbc.update("delete from audit_log where entity_type = 'PAYMENT' and entity_id in "
                    + "(select id from payment where reference_no = ?)", suffix);
            jdbc.update("delete from payment where reference_no = ?", suffix);
            jdbc.update("delete from audit_log where entity_type = 'INVOICE' and entity_id in (select id from invoice where contract_id = ?)", contract);
            jdbc.update("delete from invoice_line where invoice_id in (select id from invoice where contract_id = ?)", contract);
            jdbc.update("delete from invoice where contract_id = ?", contract);
            for (Long id : orderIds) {
                jdbc.update("delete from order_status_history where order_id = ?", id);
                jdbc.update("delete from shipment_order where id = ?", id);
            }
            jdbc.update("delete from contract where id = ?", contract);
        }
    }
}
