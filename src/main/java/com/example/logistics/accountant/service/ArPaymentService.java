package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.RecordPaymentRequest;
import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArCustomerRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.accountant.repository.ArPaymentAllocationRepository;
import com.example.logistics.accountant.repository.ArPaymentRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.AdjustmentNote;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.Payment;
import com.example.logistics.entities.PaymentAllocation;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.InvoiceStatus;
import com.example.logistics.entities.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Records sender payments and allocates them to outstanding invoices. */
@Service
@RequiredArgsConstructor
public class ArPaymentService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999999.99");
    private static final List<InvoiceStatus> PAYABLE_STATUSES = List.of(
            InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.PAID, InvoiceStatus.OVERDUE);
    public static final List<String> METHODS = List.of("BANK_TRANSFER", "CASH", "OTHER");

    private final ArCustomerRepository customers;
    private final ArInvoiceRepository invoices;
    private final ArAdjustmentNoteRepository adjustments;
    private final ArPaymentRepository payments;
    private final ArPaymentAllocationRepository allocations;
    private final UserAccountRepository users;
    private final AuditService audit;

    public record SenderOption(Long id, String name, String code) {
    }

    public record InvoiceOption(Long id, String number, LocalDate issueDate, BigDecimal balance) {
    }

    public record InvoicePaymentContext(SenderOption sender, InvoiceOption invoice) {
    }

    /**
     * Loads the sender and balance belonging to a selected invoice.
     *
     * @param invoiceId selected invoice ID
     * @return payment context for that invoice
     */
    @Transactional(readOnly = true)
    public InvoicePaymentContext invoiceContext(Long invoiceId) {
        Invoice invoice = invoices.findById(invoiceId)
                .orElseThrow(() -> new ArBillingException("Invoice not found."));
        Customer customer = invoice.getCustomer();
        SenderOption sender = new SenderOption(customer.getId(), customer.getName(), customer.getCode());
        return new InvoicePaymentContext(sender, option(invoice, adjustmentNets(List.of(invoice))));
    }

    /** Lists business senders available for payment recording. */
    @Transactional(readOnly = true)
    public List<SenderOption> senders() {
        return customers.findByCustomerTypeOrderByNameAsc(CustomerType.BUSINESS).stream()
                .map(customer -> new SenderOption(customer.getId(), customer.getName(), customer.getCode()))
                .toList();
    }

    /** Lists outstanding invoices for a sender in FIFO order. */
    @Transactional(readOnly = true)
    public List<InvoiceOption> payableInvoices(Long customerId) {
        if (customerId == null) {
            return List.of();
        }
        List<Invoice> candidates = invoices.findByCustomerIdAndStatusInOrderByIssueDateAscIdAsc(
                customerId, PAYABLE_STATUSES);
        Map<Long, BigDecimal> nets = adjustmentNets(candidates);
        return candidates.stream()
                .map(invoice -> option(invoice, nets))
                .filter(option -> option.balance().signum() > 0)
                .toList();
    }

    /**
     * Records the payment and updates invoice balances atomically.
     *
     * @param request payment details
     * @param actorEmail recording accountant's email
     * @return recorded payment ID
     */
    @Transactional
    public Long record(RecordPaymentRequest request, String actorEmail) {
        validate(request);
        Customer customer = customers.lockById(request.customerId())
                .orElseThrow(() -> new ArBillingException("Sender not found."));
        if (customer.getCustomerType() != CustomerType.BUSINESS) {
            throw new ArBillingException("Select a business sender.");
        }
        List<Invoice> locked = invoices.lockForPayment(customer.getId(), PAYABLE_STATUSES);
        Map<Long, BigDecimal> nets = adjustmentNets(locked);
        var balances = locked.stream().map(invoice -> new ArPaymentAllocator.Balance(
                invoice.getId(), invoice.getIssueDate(), balance(invoice, nets))).toList();
        var plan = ArPaymentAllocator.allocate(balances, request.invoiceId(), request.amount());
        UserAccount actor = users.findByEmailIgnoreCase(actorEmail)
                .orElseThrow(() -> new ArBillingException("Recording account not found."));
        Payment payment = payments.save(payment(request, customer, actor));
        apply(payment, plan, locked, nets);
        audit.record(actor, "PAYMENT", payment.getId(), "RECORD", null,
                Map.of("customerId", customer.getId(), "amount", request.amount(), "allocations", plan.size()));
        return payment.getId();
    }

    private void apply(Payment payment, List<ArPaymentAllocator.Allocation> plan,
                       List<Invoice> locked, Map<Long, BigDecimal> nets) {
        Map<Long, Invoice> byId = locked.stream().collect(Collectors.toMap(Invoice::getId, Function.identity()));
        List<PaymentAllocation> entries = plan.stream().map(part -> {
            Invoice invoice = byId.get(part.invoiceId());
            invoice.setPaidAmount(invoice.getPaidAmount().add(part.amount()));
            ArInvoiceBalance.refreshStatus(invoice, nets.getOrDefault(invoice.getId(), BigDecimal.ZERO));
            PaymentAllocation entry = new PaymentAllocation();
            entry.setPayment(payment);
            entry.setInvoice(invoice);
            entry.setAmount(part.amount());
            return entry;
        }).toList();
        allocations.saveAll(entries);
    }

    private Map<Long, BigDecimal> adjustmentNets(List<Invoice> candidates) {
        if (candidates.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = candidates.stream().map(Invoice::getId).toList();
        return adjustments.findByInvoiceIdInAndStatus(ids, RequestStatus.APPROVED).stream()
                .collect(Collectors.groupingBy(note -> note.getInvoice().getId(),
                        Collectors.reducing(BigDecimal.ZERO, ArPaymentService::signedAmount, BigDecimal::add)));
    }

    private static BigDecimal signedAmount(AdjustmentNote note) {
        return note.getDirection() == AdjustmentDirection.DECREASE ? note.getAmount().negate() : note.getAmount();
    }

    private static BigDecimal balance(Invoice invoice, Map<Long, BigDecimal> nets) {
        return ArInvoiceBalance.outstanding(invoice, nets.getOrDefault(invoice.getId(), BigDecimal.ZERO));
    }

    private static InvoiceOption option(Invoice invoice, Map<Long, BigDecimal> nets) {
        return new InvoiceOption(invoice.getId(), invoice.getInvoiceNo(), invoice.getIssueDate(), balance(invoice, nets));
    }

    private static Payment payment(RecordPaymentRequest request, Customer customer, UserAccount actor) {
        Payment payment = new Payment();
        payment.setCustomer(customer);
        payment.setRecordedBy(actor);
        payment.setAmount(request.amount());
        payment.setPaidAt(request.paidDate().atStartOfDay(ZONE).toInstant());
        payment.setMethod(request.method());
        payment.setReferenceNo(request.referenceNo());
        payment.setDocumentUrl(request.documentUrl());
        return payment;
    }

    private static void validate(RecordPaymentRequest request) {
        if (request.customerId() == null || request.amount() == null || request.paidDate() == null) {
            throw new ArBillingException("Sender, amount, and payment date are required.");
        }
        if (request.amount().signum() <= 0 || request.amount().compareTo(MAX_AMOUNT) > 0
                || request.amount().stripTrailingZeros().scale() > 2) {
            throw new ArBillingException("Enter a positive amount with at most two decimal places.");
        }
        if (request.paidDate().isAfter(LocalDate.now(ZONE)) || request.method() == null
                || !METHODS.contains(request.method())) {
            throw new ArBillingException("Enter a valid payment date and method.");
        }
        if ((request.referenceNo() != null && request.referenceNo().length() > 50)
                || (request.documentUrl() != null && request.documentUrl().length() > 500)) {
            throw new ArBillingException("The document reference or location is too long.");
        }
    }
}
