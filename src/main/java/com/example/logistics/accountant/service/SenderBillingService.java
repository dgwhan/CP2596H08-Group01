package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.ArInvoiceListItem;
import com.example.logistics.accountant.repository.ArEligibleOrderRepository;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.sender.service.SenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** ACC-3 nhìn từ phía Sender: chỉ hóa đơn đã phát hành của chính khách đang đăng nhập. */
@Service
@RequiredArgsConstructor
public class SenderBillingService {
    private final SenderService senders;
    private final ArInvoiceService invoices;
    private final ArEligibleOrderRepository eligibleOrders;

    public record Item(Invoice invoice, BigDecimal balance) {}

    /** {@code contract} null: không có trả sau. {@code creditLeft} null: hợp đồng chưa đặt hạn mức. */
    public record Overview(List<ArInvoiceListItem> invoices, BigDecimal outstanding, BigDecimal overdue,
                           BigDecimal unbilled, Contract contract, BigDecimal creditLeft) {}

    @Transactional(readOnly = true)
    public Overview overview(String email) {
        Customer sender = senders.current(email);
        List<ArInvoiceListItem> items = invoices.customerInvoices(sender.getId());
        BigDecimal outstanding = sum(items);
        BigDecimal unbilled = eligibleOrders.sumUnbilled(sender.getId(),
                List.of(OrderStatus.DELIVERED, OrderStatus.RETURNED), FeeSettlement.SENDER_PAY);
        Contract contract = sender.hasRunningContract(LocalDate.now()) ? sender.getContract() : null;
        // credit_limit mặc định 0 trong DB nghĩa là chưa đặt
        BigDecimal creditLeft = contract == null || contract.getCreditLimit().signum() == 0 ? null
                : contract.getCreditLimit().subtract(outstanding).subtract(unbilled);
        return new Overview(items, outstanding, sum(items.stream().filter(ArInvoiceListItem::overdue).toList()),
                unbilled, contract, creditLeft);
    }

    @Transactional(readOnly = true)
    public Optional<Item> ownInvoice(String email, Long invoiceId) {
        return invoices.customerInvoices(senders.current(email).getId()).stream()
                .filter(i -> i.invoice().getId().equals(invoiceId)).findFirst()
                .map(i -> new Item(i.invoice(), i.balance()));
    }

    private static BigDecimal sum(List<ArInvoiceListItem> items) {
        return items.stream().map(ArInvoiceListItem::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
