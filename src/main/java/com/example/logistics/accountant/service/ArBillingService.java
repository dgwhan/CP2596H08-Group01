package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.ArEligibleOrderRepository;
import com.example.logistics.accountant.repository.ArInvoiceRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.InvoiceSource;
import com.example.logistics.entities.enums.InvoiceStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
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

@Service
@RequiredArgsConstructor
public class ArBillingService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ArEligibleOrderRepository orders;
    private final ArInvoiceRepository invoices;
    private final EntityManager em;
    private final AuditService audit;
    private final OrderItemRepository orderItems;
    private final OrderFeeLineRepository orderFees;

    public record Line(Long orderId, String waybillNo, LocalDate completedOn, boolean carriedOver,
                       BigDecimal fee, BigDecimal surcharge, BigDecimal discount, BigDecimal total) {}

    public record Preview(Long customerId, String customerName, Long contractId, String contractNo,
                          LocalDate ref, LocalDate periodFrom, LocalDate periodTo, LocalDate dueDate,
                          List<Line> lines, BigDecimal carriedTotal, BigDecimal total) {}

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

    @Transactional(readOnly = true)
    public OrderDetail orderDetail(Long orderId, Long customerId, Long contractId) {
        ShipmentOrder order = orders.findById(orderId)
                .orElseThrow(() -> new IllegalStateException("Order not found."));
        Contract contract = order.getContract();
        if (contract == null || !Objects.equals(contract.getId(), contractId)
                || !Objects.equals(order.getCustomer().getId(), customerId)
                || !Objects.equals(contract.getCustomer().getId(), customerId)
                || order.getCustomer().getCustomerType() != CustomerType.BUSINESS
                || order.getFeeSettlement() != FeeSettlement.SENDER_PAY
                || order.getCodAmount().signum() != 0) {
            throw new IllegalStateException("Order does not belong to this billing contract.");
        }
        ItemDetail item = orderItems.findFirstByOrderIdOrderById(orderId)
                .map(i -> new ItemDetail(i.getItemType(), i.getDescription(), i.getQuantity(), i.getWeightKg()))
                .orElse(null);
        List<FeeDetail> fees = orderFees.findByOrderIdOrderById(orderId).stream()
                .map(f -> new FeeDetail(feeLabel(f), f.getAmount())).toList();
        return new OrderDetail(order.getWaybillNo(), order.getCustomer().getName(), contract.getContractNo(),
                order.getStatus().getLabel(), order.getServiceType().name(), order.getPickupDate(),
                order.getPickupAddressLine(), order.getRecipientName(), order.getDeliveryAddressLine(),
                order.getShippingFee(), order.getSurchargeTotal(), order.getDiscountAmount(), order.getTotalFee(), item, fees);
    }

    private static String feeLabel(OrderFeeLine fee) {
        if (fee.getLineType() == com.example.logistics.entities.enums.FeeLineType.BASE) {
            return "Overweight charge".equals(fee.getDescription()) ? "Overweight charge" : "Base rate";
        }
        if (fee.getSurcharge() == null) return fee.getDescription();
        return switch (fee.getSurcharge().getCode()) {
            case "FUEL" -> "Fuel surcharge";
            case "COD_FEE" -> "COD fee";
            case "REMOTE_AREA" -> "Remote area surcharge";
            case "BULKY" -> "Bulky goods surcharge";
            default -> fee.getDescription();
        };
    }

    @Transactional(readOnly = true)
    public Preview preview(Long customerId, Long contractId, LocalDate ref) {
        return build(customerId, em.find(Contract.class, contractId), ref);
    }

    @Transactional
    public String issue(Long customerId, Long contractId, LocalDate ref,
                        BigDecimal expectedTotal, String actorEmail) {
        Contract contract = em.find(Contract.class, contractId, LockModeType.PESSIMISTIC_WRITE);
        Preview p = build(customerId, contract, ref);
        if (p.lines().isEmpty()) throw new IllegalStateException("No orders left to bill for this period.");
        if (p.total().compareTo(expectedTotal) != 0) {
            throw new IllegalStateException("Orders changed since the preview. Preview again.");
        }

        LocalDate today = LocalDate.now(ZONE);
        Number seq = (Number) em.createNativeQuery("select nextval('app_id_seq')").getSingleResult();

        Invoice invoice = new Invoice();
        invoice.setCustomer(em.getReference(Customer.class, customerId));
        invoice.setContract(contract);
        invoice.setIssuedBy(em.createQuery("select u from UserAccount u where u.email = :email", UserAccount.class)
                .setParameter("email", actorEmail).getSingleResult());
        invoice.setInvoiceNo("INV-" + today.format(DateTimeFormatter.ofPattern("yyyyMM")) + "-" + seq);
        invoice.setSourceType(InvoiceSource.ORDER);
        invoice.setPeriodFrom(p.periodFrom());
        invoice.setPeriodTo(p.periodTo());
        invoice.setIssueDate(today);
        invoice.setDueDate(p.dueDate());
        invoice.setSubtotal(sum(p.lines(), l -> l.fee().add(l.surcharge())));
        invoice.setDiscountTotal(sum(p.lines(), Line::discount));
        invoice.setCompensationDeduct(BigDecimal.ZERO);
        invoice.setTotalAmount(p.total());
        invoice.setPaidAmount(BigDecimal.ZERO);
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoices.save(invoice);

        for (Line l : p.lines()) {
            InvoiceLine line = new InvoiceLine();
            line.setInvoice(invoice);
            line.setOrder(em.getReference(ShipmentOrder.class, l.orderId()));
            line.setFeeAmount(l.fee());
            line.setSurchargeAmount(l.surcharge());
            line.setDiscountAmount(l.discount());
            line.setLineTotal(l.total());
            em.persist(line);
        }
        audit.record(invoice.getIssuedBy(), "INVOICE", invoice.getId(), "ISSUE", null,
                Map.of("invoiceNo", invoice.getInvoiceNo(), "customerId", customerId,
                        "contractId", contractId, "periodFrom", p.periodFrom().toString(),
                        "periodTo", p.periodTo().toString(), "total", p.total(), "orderCount", p.lines().size()));
        return invoice.getInvoiceNo();
    }

    private Preview build(Long customerId, Contract contract, LocalDate ref) {
        if (contract == null) throw new IllegalStateException("Contract not found.");
        Customer customer = contract.getCustomer();
        if (customer == null || !Objects.equals(customer.getId(), customerId)
                || customer.getCustomerType() != CustomerType.BUSINESS) {
            throw new IllegalStateException("Select a business customer and their contract.");
        }
        LocalDate today = LocalDate.now(ZONE);
        LocalDate day = ref == null || ref.isAfter(today) ? today : ref;
        LocalDate from;
        LocalDate end;
        switch (contract.getBillingCycle().name()) {
            case "WEEKLY" -> {
                from = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                end = from.plusDays(6);
            }
            case "BIWEEKLY", "SEMI_MONTHLY" -> {
                from = day.withDayOfMonth(day.getDayOfMonth() <= 15 ? 1 : 16);
                end = day.getDayOfMonth() <= 15 ? day.withDayOfMonth(15) : day.withDayOfMonth(day.lengthOfMonth());
            }
            case "MONTHLY" -> {
                from = day.withDayOfMonth(1);
                end = day.withDayOfMonth(day.lengthOfMonth());
            }
            default -> throw new IllegalStateException("Unsupported billing cycle: " + contract.getBillingCycle());
        }
        LocalDate to = end.isAfter(today) ? today : end;

        List<Line> lines = orders.findBillable(customerId, contract.getId(), to).stream()
                .map(r -> {
                    if (r.getCompletedOn() == null) {
                        throw new IllegalStateException("Missing completion history for waybill " + r.getWaybillNo() + ".");
                    }
                    LocalDate done = LocalDate.parse(r.getCompletedOn());
                    return new Line(r.getOrderId(), r.getWaybillNo(), done, done.isBefore(from),
                            r.getShippingFee(), r.getSurchargeTotal(), r.getDiscountAmount(), r.getTotalFee());
                })
                .toList();

        return new Preview(customerId, customer.getName(),
                contract.getId(), contract.getContractNo(), day, from, to,
                today.plusDays(contract.getPaymentTermDays()), lines,
                sum(lines.stream().filter(Line::carriedOver).toList(), Line::total),
                sum(lines, Line::total));
    }

    private static BigDecimal sum(List<Line> lines, Function<Line, BigDecimal> field) {
        return lines.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
