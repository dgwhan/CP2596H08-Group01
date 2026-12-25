package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.ArEligibleOrderRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.accountant.repository.ArBillingStore;
import com.example.logistics.accountant.dto.BillableFilter;
import com.example.logistics.accountant.dto.BillingPreviewRequest;
import com.example.logistics.accountant.dto.IssueInvoiceRequest;
import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.Invoice;
import com.example.logistics.entities.InvoiceLine;
import com.example.logistics.entities.OrderFeeLine;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.FeeLineType;
import com.example.logistics.entities.enums.InvoiceSource;
import com.example.logistics.entities.enums.InvoiceStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Prepares billing previews and issues invoices for eligible contract orders.
 */
@Service
@RequiredArgsConstructor
public class ArBillingService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ArEligibleOrderRepository orders;
    private final ArInvoiceRepository invoices;
    private final ArBillingStore store;
    private final AuditService audit;
    private final OrderItemRepository orderItems;
    private final OrderFeeLineRepository orderFees;

    public record Line(Long orderId, String waybillNo, LocalDate completedOn, boolean carriedOver,
                       BigDecimal fee, BigDecimal surcharge, BigDecimal discount, BigDecimal total) {}

    public record Preview(Long customerId, String customerName, Long contractId, String contractNo,
                          LocalDate ref, LocalDate periodFrom, LocalDate periodTo, LocalDate dueDate,
                          List<Line> lines, BigDecimal carriedTotal, BigDecimal total) {}

    public record PagedPreview(Long customerId, String customerName, Long contractId, String contractNo,
                               LocalDate ref, LocalDate periodFrom, LocalDate periodTo, LocalDate dueDate,
                               Page<Line> page, long orderCount, BigDecimal carriedTotal, BigDecimal total) {}

    private record Period(Contract contract, Customer customer, LocalDate ref, LocalDate from,
                          LocalDate to, LocalDate dueDate) {}

    public record OrderDetail(String waybillNo, String customerName, String contractNo, String status,
                              String serviceType, LocalDate pickupDate, String pickupAddress,
                              String recipientName, String deliveryAddress, BigDecimal fee,
                              BigDecimal surcharge, BigDecimal discount, BigDecimal total,
                              ItemDetail item, List<FeeDetail> feeLines) {}
    public record ItemDetail(String type, String description, Integer quantity, BigDecimal weightKg) {
        public String weightLabel() {
            return weightKg == null ? "—" : weightKg.stripTrailingZeros().toPlainString() + " kg";
        }
    }
    public record FeeDetail(String description, BigDecimal amount) {}

    /**
     * Loads the order information shown from a billing preview.
     *
     * @param orderId order ID
     * @param customerId billing customer ID
     * @param contractId billing contract ID
     * @return order details
     */
    @Transactional(readOnly = true)
    public OrderDetail orderDetail(Long orderId, Long customerId, Long contractId) {
        ShipmentOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ArBillingException("Order not found."));
        Contract contract = order.getContract();
        if (contract == null || !Objects.equals(contract.getId(), contractId)
                || !Objects.equals(order.getCustomer().getId(), customerId)
                || !Objects.equals(contract.getCustomer().getId(), customerId)
                || order.getCustomer().getCustomerType() != CustomerType.BUSINESS
                || order.getFeeSettlement() != FeeSettlement.SENDER_PAY
                || order.getCodAmount().signum() != 0) {
            throw new ArBillingException("Order does not belong to this billing contract.");
        }
        ItemDetail item = orderItems.findFirstByOrderIdOrderById(orderId)
                .map(i -> new ItemDetail(i.getItemType(), i.getDescription(), i.getQuantity(), i.getWeightKg()))
                .orElse(null);
        List<FeeDetail> fees = orderFees.findByOrderIdOrderById(orderId).stream()
                .map(f -> new FeeDetail(feeLabel(f), f.getAmount())).toList();
        return new OrderDetail(order.getWaybillNo(), order.getCustomer().getName(), contract.getContractNo(),
                order.getStatus().getLabel(), order.getServiceType().name(), order.getPickupDate(),
                order.getPickupAddressLine(), order.getRecipientName(), order.getDeliveryAddressLine(),
                order.getShippingFee(), order.getSurchargeTotal(), order.getDiscountAmount(),
                order.getTotalFee(), item, fees);
    }

    private static String feeLabel(OrderFeeLine fee) {
        if (fee.getLineType() == FeeLineType.BASE) {
            return "Overweight charge".equals(fee.getDescription()) ? "Overweight charge" : "Base rate";
        }
        if (fee.getSurcharge() == null) {
            return fee.getDescription();
        }
        return switch (fee.getSurcharge().getCode()) {
            case "FUEL" -> "Fuel surcharge";
            case "COD_FEE" -> "COD fee";
            case "REMOTE_AREA" -> "Remote area surcharge";
            case "BULKY" -> "Bulky goods surcharge";
            default -> fee.getDescription();
        };
    }

    /**
     * Prepares the complete preview used when issuing an invoice.
     *
     * @param customerId billing customer ID
     * @param contractId billing contract ID
     * @param ref date within the billing period
     * @return preview of all eligible orders
     */
    @Transactional(readOnly = true)
    public Preview preview(Long customerId, Long contractId, LocalDate ref) {
        return build(customerId, findContract(contractId), ref);
    }

    /**
     * Loads a page of orders and totals for the complete billing period.
     *
     * @param request preview scope and filters
     * @param pageable requested page
     * @return paged preview with unfiltered totals
     */
    @Transactional(readOnly = true)
    public PagedPreview previewPage(BillingPreviewRequest request, Pageable pageable) {
        Period period = period(request.customerId(), findContract(request.contractId()), request.ref());
        BillableFilter filter = filter(request, period);
        var summary = orders.billableSummary(filter);
        if (summary.getMissingHistoryCount() > 0) {
            throw new ArBillingException("Some billable orders are missing completion history.");
        }
        Page<Line> lines = orders.findBillablePage(filter, pageable).map(row -> line(row, period.from()));
        return new PagedPreview(request.customerId(), period.customer().getName(), request.contractId(),
                period.contract().getContractNo(), period.ref(), period.from(), period.to(), period.dueDate(),
                lines, summary.getOrderCount(), summary.getPriorTotal(), summary.getTotal());
    }

    private static BillableFilter filter(BillingPreviewRequest request, Period period) {
        String query = request.query() == null ? "" : request.query();
        return new BillableFilter(request.customerId(), request.contractId(), period.from(), period.to(),
                query, request.isPriorOnly());
    }

    /**
     * Issues an invoice after verifying the current billing scope and confirmed total.
     *
     * @param request confirmed invoice scope
     * @param actorEmail email of the issuing accountant
     * @return generated invoice number
     */
    @Transactional
    public String issue(IssueInvoiceRequest request, String actorEmail) {
        requireContractId(request.contractId());
        Contract contract = store.lockContract(request.contractId())
                .orElseThrow(() -> new ArBillingException("Contract not found."));
        Preview preview = build(request.customerId(), contract, request.ref());
        validateIssue(preview, request.expectedTotal());
        Invoice invoice = createInvoice(contract, preview, actorEmail);
        invoices.save(invoice);
        preview.lines().forEach(line -> saveLine(invoice, line));
        audit.record(invoice.getIssuedBy(), "INVOICE", invoice.getId(), "ISSUE", null,
                Map.of("invoiceNo", invoice.getInvoiceNo(), "customerId", request.customerId(),
                        "contractId", request.contractId(), "periodFrom", preview.periodFrom().toString(),
                        "periodTo", preview.periodTo().toString(), "total", preview.total(),
                        "orderCount", preview.lines().size()));
        return invoice.getInvoiceNo();
    }

    private static void validateIssue(Preview preview, BigDecimal expectedTotal) {
        if (expectedTotal == null) {
            throw new ArBillingException("Confirm the invoice total before issuing.");
        }
        if (preview.lines().isEmpty()) {
            throw new ArBillingException("No orders left to bill for this period.");
        }
        if (preview.total().compareTo(expectedTotal) != 0) {
            throw new ArBillingException("Orders changed since the preview. Preview again.");
        }
    }

    private Contract findContract(Long contractId) {
        requireContractId(contractId);
        return store.findContract(contractId).orElseThrow(() -> new ArBillingException("Contract not found."));
    }

    private static void requireContractId(Long contractId) {
        if (contractId == null) {
            throw new ArBillingException("Select a billing contract.");
        }
    }

    private Invoice createInvoice(Contract contract, Preview preview, String actorEmail) {
        LocalDate today = LocalDate.now(ZONE);
        Number seq = store.nextInvoiceNumber();
        Invoice invoice = new Invoice();
        invoice.setCustomer(contract.getCustomer());
        invoice.setContract(contract);
        invoice.setIssuedBy(store.findActor(actorEmail));
        invoice.setInvoiceNo("INV-" + today.format(DateTimeFormatter.ofPattern("yyyyMM")) + "-" + seq);
        invoice.setSourceType(InvoiceSource.ORDER);
        invoice.setPeriodFrom(preview.periodFrom());
        invoice.setPeriodTo(preview.periodTo());
        invoice.setIssueDate(today);
        invoice.setDueDate(preview.dueDate());
        invoice.setSubtotal(sum(preview.lines(), line -> line.fee().add(line.surcharge())));
        invoice.setDiscountTotal(sum(preview.lines(), Line::discount));
        invoice.setCompensationDeduct(BigDecimal.ZERO);
        invoice.setTotalAmount(preview.total());
        invoice.setPaidAmount(BigDecimal.ZERO);
        invoice.setStatus(InvoiceStatus.ISSUED);
        return invoice;
    }

    private void saveLine(Invoice invoice, Line amount) {
        InvoiceLine line = new InvoiceLine();
        line.setInvoice(invoice);
        line.setFeeAmount(amount.fee());
        line.setSurchargeAmount(amount.surcharge());
        line.setDiscountAmount(amount.discount());
        line.setLineTotal(amount.total());
        store.saveLine(line, amount.orderId());
    }

    private Preview build(Long customerId, Contract contract, LocalDate ref) {
        Period period = period(customerId, contract, ref);
        BillableFilter filter = new BillableFilter(customerId, contract.getId(), period.from(), period.to(), "", false);
        List<Line> lines = orders.findBillable(filter).stream()
                .map(row -> line(row, period.from())).toList();
        return new Preview(customerId, period.customer().getName(),
                contract.getId(), contract.getContractNo(), period.ref(), period.from(), period.to(), period.dueDate(),
                lines, sum(lines.stream().filter(Line::carriedOver).toList(), Line::total), sum(lines, Line::total));
    }

    private static Line line(ArEligibleOrderRepository.BillableRow row, LocalDate from) {
        if (row.getCompletedOn() == null) {
            throw new ArBillingException("Missing completion history for waybill " + row.getWaybillNo() + ".");
        }
        LocalDate done = LocalDate.parse(row.getCompletedOn());
        return new Line(row.getOrderId(), row.getWaybillNo(), done, done.isBefore(from),
                row.getShippingFee(), row.getSurchargeTotal(), row.getDiscountAmount(), row.getTotalFee());
    }

    private static Period period(Long customerId, Contract contract, LocalDate ref) {
        if (contract == null) {
            throw new ArBillingException("Contract not found.");
        }
        Customer customer = contract.getCustomer();
        if (customer == null || !Objects.equals(customer.getId(), customerId)
                || customer.getCustomerType() != CustomerType.BUSINESS) {
            throw new ArBillingException("Select a business customer and their contract.");
        }
        LocalDate today = LocalDate.now(ZONE);
        LocalDate day = ref == null || ref.isAfter(today) ? today : ref;
        DateRange range = billingRange(day, contract);
        LocalDate to = range.to().isAfter(today) ? today : range.to();
        return new Period(contract, customer, day, range.from(), to, today.plusDays(contract.getPaymentTermDays()));
    }

    private record DateRange(LocalDate from, LocalDate to) {
    }

    private static DateRange billingRange(LocalDate day, Contract contract) {
        LocalDate from;
        LocalDate end;
        switch (contract.getBillingCycle().name()) {
            case "WEEKLY" -> {
                from = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                end = from.plusDays(6);
            }
            case "BIWEEKLY", "SEMI_MONTHLY" -> {
                from = day.withDayOfMonth(day.getDayOfMonth() <= 15 ? 1 : 16);
                end = day.getDayOfMonth() <= 15
                        ? day.withDayOfMonth(15) : day.withDayOfMonth(day.lengthOfMonth());
            }
            case "MONTHLY" -> {
                from = day.withDayOfMonth(1);
                end = day.withDayOfMonth(day.lengthOfMonth());
            }
            default -> throw new ArBillingException("Unsupported billing cycle: " + contract.getBillingCycle());
        }
        return new DateRange(from, end);
    }

    private static BigDecimal sum(List<Line> lines, Function<Line, BigDecimal> field) {
        return lines.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
