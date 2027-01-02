package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.dto.GoodsForm;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.order.repository.OrderChangeRequestRepository;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.pricing.dto.QuoteResponse;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.pricing.service.PricingService;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Các service đơn hàng thật nối với repository giả, dùng chung cho test tạo, đổi và chuyển trạng thái. */
abstract class OrderServiceFixture {
    protected final ShipmentOrderRepository orders = mock(ShipmentOrderRepository.class);
    protected final OrderStatusHistoryRepository history = mock(OrderStatusHistoryRepository.class);
    protected final SenderService senders = mock(SenderService.class);
    protected final UserAccountRepository users = mock(UserAccountRepository.class);
    protected final WardCatalogRepository wards = mock(WardCatalogRepository.class);
    protected final PricingService pricing = mock(PricingService.class);
    protected final PriceTableRepository priceTables = mock(PriceTableRepository.class);
    protected final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    protected final OrderItemRepository items = mock(OrderItemRepository.class);
    protected final OrderFeeLineRepository fees = mock(OrderFeeLineRepository.class);
    protected final OrderChangeRequestRepository changes = mock(OrderChangeRequestRepository.class);
    protected final AuditService audit = mock(AuditService.class);
    private final SurchargeRepository surcharges = mock(SurchargeRepository.class);
    protected final SenderOrderAccess access = new SenderOrderAccess(orders, senders);
    protected final OrderFeeService feeService = new OrderFeeService(fees, wards, pricing, priceTables, surcharges);
    protected final OrderStatusService statuses = new OrderStatusService(orders, history, users,
            org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class));
    protected final OrderCreationService creation = new OrderCreationService(orders, items, users, access, feeService, statuses, events);
    protected final OrderChangeService change = new OrderChangeService(orders, items, fees, changes, senders, users, access,
            feeService, statuses, audit);

    protected final Customer customer = new Customer();

    @BeforeEach
    void setUp() {
        customer.setId(1L);
        customer.setStatus(CustomerStatus.ACTIVE);
        when(senders.current("me@test")).thenReturn(customer);
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(new UserAccount()));
        WardCatalog ward = new WardCatalog();
        ward.setCode("W1");
        ward.setName("Ward 1");
        ward.setProvince(new Province());
        ward.setZone(new PricingZone());
        when(wards.findByCodeIgnoreCaseAndIsActiveTrue("W1")).thenReturn(Optional.of(ward));
        when(orders.nextWaybillNo()).thenReturn("KG0000000001");
        when(priceTables.getReferenceById(7L)).thenReturn(new PriceTable());
    }

    protected ShipmentOrder existing(OrderStatus status) {
        ShipmentOrder o = new ShipmentOrder();
        o.setId(5L);
        o.setWaybillNo("KG1");
        o.setCustomer(customer);
        o.setStatus(status);
        when(orders.lockByWaybillNo("KG1")).thenReturn(Optional.of(o));
        return o;
    }

    /** Đơn Đã xác nhận, phí cũ 20.000. */
    protected ShipmentOrder confirmed() {
        ShipmentOrder o = existing(OrderStatus.CONFIRMED);
        OrderForm f = form();
        WardCatalog ward = wards.findByCodeIgnoreCaseAndIsActiveTrue("W1").orElseThrow();
        o.setPickupContact(f.getPickupContact());
        o.setPickupPhone(f.getPickupPhone());
        o.setPickupWard(ward);
        o.setPickupAddressLine(f.getPickupAddressLine());
        o.setPickupDate(f.getPickupDate());
        o.setPickupSlot(f.getPickupSlot());
        o.setRecipientName(f.getRecipientName());
        o.setRecipientPhone(f.getRecipientPhone());
        o.setDeliveryWard(ward);
        o.setDeliveryAddressLine(f.getDeliveryAddressLine());
        o.setServiceType(f.getServiceType());
        o.setTotalFee(new BigDecimal("20000.00"));
        OrderItem i = new OrderItem();
        i.setItemType(f.getGoodsType().name());
        i.setQuantity(f.getQuantity());
        i.setWeightKg(f.getWeightKg());
        i.setLengthCm(f.getLengthCm());
        i.setWidthCm(f.getWidthCm());
        i.setHeightCm(f.getHeightCm());
        when(items.findFirstByOrderIdOrderById(5L)).thenReturn(Optional.of(i));
        when(fees.findByOrderIdOrderById(5L)).thenReturn(List.of(fee("Base rate", 18000), fee("Old fee", 2000)));
        return o;
    }

    protected static OrderFeeLine fee(String name, long amount) {
        OrderFeeLine l = new OrderFeeLine();
        l.setDescription(name);
        l.setAmount(BigDecimal.valueOf(amount));
        return l;
    }

    protected static QuoteResponse quote(long total) {
        return new QuoteResponse("q", "VND",
                new QuoteResponse.PriceTableInfo(7L, "PT", LocalDate.now(), null, 5000),
                new QuoteResponse.Route("A", "B"),
                new QuoteResponse.Weights(new BigDecimal("3"), BigDecimal.ONE, new BigDecimal("3")), 18000,
                List.of(new QuoteResponse.FeeLine("BASE_RATE", "Base rate", "BASE", "FIXED", null, BigDecimal.TEN, 18000),
                        new QuoteResponse.FeeLine("COD_FEE", "COD", "SURCHARGE", "FIXED", null, BigDecimal.TEN, total - 18000)),
                0, new QuoteResponse.Tax(null, null, null), total, List.of());
    }

    protected ShipmentOrder savedOrder() {
        ArgumentCaptor<ShipmentOrder> c = ArgumentCaptor.forClass(ShipmentOrder.class);
        verify(orders).save(c.capture());
        return c.getValue();
    }

    protected OrderStatusHistory recorded() {
        ArgumentCaptor<OrderStatusHistory> c = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(history).save(c.capture());
        return c.getValue();
    }

    protected void quoteFails(String code) {
        when(pricing.quote(any(), any()))
                .thenThrow(new ApiException(code, "problem", HttpStatus.UNPROCESSABLE_ENTITY));
    }

    protected static GoodsForm electronics() {
        GoodsForm g = new GoodsForm();
        g.setGoodsType(GoodsType.ELECTRONICS);
        g.setQuantity(1);
        g.setWeightKg(new BigDecimal("4"));
        g.setLengthCm(BigDecimal.TEN);
        g.setWidthCm(BigDecimal.TEN);
        g.setHeightCm(BigDecimal.TEN);
        g.setServiceType(ServiceType.EXPRESS);
        return g;
    }

    protected static OrderForm form() {
        OrderForm f = new OrderForm();
        f.setPickupContact("An");
        f.setPickupPhone("0901000001");
        f.setPickupWardCode("W1");
        f.setPickupAddressLine("1 A");
        f.setPickupDate(LocalDate.now().plusDays(1));
        f.setPickupSlot(PickupSlot.MORNING);
        f.setRecipientName("Binh");
        f.setRecipientPhone("0912345678");
        f.setDeliveryWardCode("W1");
        f.setDeliveryAddressLine("2 B");
        f.setGoodsType(GoodsType.GENERAL);
        f.setQuantity(2);
        f.setWeightKg(new BigDecimal("1.5"));
        f.setLengthCm(BigDecimal.TEN);
        f.setWidthCm(BigDecimal.TEN);
        f.setHeightCm(BigDecimal.TEN);
        f.setServiceType(ServiceType.STANDARD);
        return f;
    }
}
