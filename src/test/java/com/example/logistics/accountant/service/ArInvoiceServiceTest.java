package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArEligibleOrderRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.entities.AdjustmentNote;
import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.RequestStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArInvoiceServiceTest {
    @Test
    void senderWithOnlyUnbilledOrdersHasDebt() {
        ArInvoiceService service = new ArInvoiceService(
                repository(ArInvoiceRepository.class, (name, args) -> List.of()),
                repository(ArAdjustmentNoteRepository.class, (name, args) -> { throw new AssertionError(name); }),
                repository(ArEligibleOrderRepository.class, (name, args) -> {
                    assertEquals("countUnbilled", name);
                    assertEquals(1L, args[0]);
                    assertEquals(List.of(OrderStatus.DELIVERED, OrderStatus.RETURNED), args[1]);
                    assertEquals(CustomerType.BUSINESS, args[2]);
                    assertEquals(FeeSettlement.SENDER_PAY, args[3]);
                    return 2L;
                }));
        assertTrue(service.hasOutstandingDebt(1L));
    }

    @Test
    void outstandingIncludesApprovedIncreaseOnPaidInvoice() {
        Invoice invoice = new Invoice();
        invoice.setId(10L);
        invoice.setTotalAmount(new BigDecimal("100"));
        invoice.setPaidAmount(new BigDecimal("100"));
        invoice.setStatus(InvoiceStatus.PAID);
        AdjustmentNote note = new AdjustmentNote();
        note.setInvoice(invoice);
        note.setDirection(AdjustmentDirection.INCREASE);
        note.setAmount(new BigDecimal("25"));
        ArInvoiceService service = new ArInvoiceService(
                repository(ArInvoiceRepository.class, (name, args) -> {
                    assertEquals("findByCustomerIdAndStatusInOrderByIssueDateAscIdAsc", name);
                    assertEquals(List.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.PAID), args[1]);
                    return List.of(invoice);
                }),
                repository(ArAdjustmentNoteRepository.class, (name, args) -> {
                    assertEquals("findByInvoiceIdInAndStatus", name);
                    assertEquals(List.of(10L), args[0]);
                    assertEquals(RequestStatus.APPROVED, args[1]);
                    return List.of(note);
                }),
                repository(ArEligibleOrderRepository.class, (name, args) -> { throw new AssertionError(name); }));
        assertEquals(0, new BigDecimal("25").compareTo(service.getCustomerOutstandingBalance(1L)));
        assertTrue(service.hasOutstandingDebt(1L));
    }

    private static <T> T repository(Class<T> type, BiFunction<String, Object[], Object> behavior) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> behavior.apply(method.getName(), args)));
    }
}
