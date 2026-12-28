package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.ArEligibleOrderRepository;
import com.example.logistics.accountant.repository.ArBillingStore;
import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.dto.IssueInvoiceRequest;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.ui.MoneyDisplay;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.BillingCycle;
import com.example.logistics.entities.enums.CustomerType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.*;

class ArBillingPreviewTest {
    private final Customer customer = customer();
    private final Contract contract = contract();

    @Test
    void formatsWeightAndCurrencyForBillingScreens() {
        assertEquals("3 kg", new ArBillingService.ItemDetail("GENERAL", null, 1, new BigDecimal("3.000")).weightLabel());
        assertEquals("3.25 kg", new ArBillingService.ItemDetail("GENERAL", null, 1, new BigDecimal("3.250")).weightLabel());
        assertEquals("78.624 đ", MoneyDisplay.vndText(new BigDecimal("78624")));
    }

    @Test
    void groupsEarlierOrdersAndUsesStoredFees() {
        var service = service(List.of(row("2025-12-31", 1), row("2026-01-10", 2)));
        var preview = service.preview(1L, 2L, LocalDate.of(2026, 1, 20));
        assertEquals(LocalDate.of(2026, 1, 1), preview.periodFrom());
        assertEquals(LocalDate.of(2026, 1, 31), preview.periodTo());
        assertTrue(preview.lines().getFirst().carriedOver());
        assertFalse(preview.lines().getLast().carriedOver());
        assertEquals(0, new BigDecimal("100").compareTo(preview.carriedTotal()));
        assertEquals(0, new BigDecimal("200").compareTo(preview.total()));
    }

    @Test
    void rejectsWrongCustomerAndMissingCompletionHistory() {
        var service = service(List.of(row(null, 1)));
        assertThrows(ArBillingException.class, () -> service.preview(9L, 2L, LocalDate.of(2026, 1, 20)));
        assertThrows(ArBillingException.class, () -> service.preview(1L, 2L, LocalDate.of(2026, 1, 20)));
    }

    @Test
    void rejectsChangedTotalBeforeIssuing() {
        var service = service(List.of(row("2026-01-10", 1)));
        var request = new IssueInvoiceRequest(1L, 2L, LocalDate.of(2026, 1, 20), new BigDecimal("99"));
        assertThrows(ArBillingException.class, () -> service.issue(request, "accountant@example.com"));
    }

    private ArBillingService service(List<ArEligibleOrderRepository.BillableRow> rows) {
        var orders = proxy(ArEligibleOrderRepository.class, (name, args) -> {
            assertEquals("findBillable", name);
            return rows;
        });
        var invoices = proxy(ArInvoiceRepository.class, (name, args) -> { throw new AssertionError(name); });
        var em = proxy(EntityManager.class, (name, args) -> {
            assertEquals("find", name);
            return contract;
        });
        return new ArBillingService(orders, invoices, new ArBillingStore(em), new AuditService(null, null), null, null);
    }

    private Customer customer() {
        Customer c = new Customer();
        c.setId(1L);
        c.setName("Business");
        c.setCustomerType(CustomerType.BUSINESS);
        return c;
    }

    private Contract contract() {
        Contract c = new Contract();
        c.setId(2L);
        c.setCustomer(customer);
        c.setContractNo("HD-1");
        c.setBillingCycle(BillingCycle.MONTHLY);
        c.setPaymentTermDays((short) 30);
        return c;
    }

    private static ArEligibleOrderRepository.BillableRow row(String date, long id) {
        return new ArEligibleOrderRepository.BillableRow() {
            public Long getOrderId() { return id; }
            public String getWaybillNo() { return "KG" + id; }
            public String getCompletedOn() { return date; }
            public BigDecimal getShippingFee() { return new BigDecimal("100"); }
            public BigDecimal getSurchargeTotal() { return BigDecimal.ZERO; }
            public BigDecimal getDiscountAmount() { return BigDecimal.ZERO; }
            public BigDecimal getTotalFee() { return new BigDecimal("100"); }
        };
    }

    private static <T> T proxy(Class<T> type, BiFunction<String, Object[], Object> behavior) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (instance, method, args) -> behavior.apply(method.getName(), args)));
    }
}
