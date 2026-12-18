package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.dto.OrderForm;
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
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrderServiceTest {
    private final ShipmentOrderRepository orders = mock(ShipmentOrderRepository.class);
    private final OrderStatusHistoryRepository history = mock(OrderStatusHistoryRepository.class);
    private final SenderService senders = mock(SenderService.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final WardCatalogRepository wards = mock(WardCatalogRepository.class);
    private final PricingService pricing = mock(PricingService.class);
    private final PriceTableRepository priceTables = mock(PriceTableRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final OrderService service = new OrderService(orders, mock(OrderItemRepository.class),
            mock(OrderFeeLineRepository.class), history, senders, users, wards, pricing, priceTables,
            mock(SurchargeRepository.class), events);

    private final Customer customer = new Customer();

    @BeforeEach
    void setUp() {
        customer.setId(1L);
        customer.setStatus(CustomerStatus.ACTIVE);
        SenderAccount sender = new SenderAccount();
        sender.setCustomer(customer);
        when(senders.current("me@test")).thenReturn(sender);
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(new UserAccount()));
        WardCatalog ward = new WardCatalog();
        ward.setCode("W1");
        ward.setZone(new PricingZone());
        when(wards.findByCodeIgnoreCaseAndIsActiveTrue("W1")).thenReturn(Optional.of(ward));
        when(orders.nextWaybillNo()).thenReturn("KG0000000001");
        when(priceTables.getReferenceById(7L)).thenReturn(new PriceTable());
    }

    @Test
    void sendingPricesTheOrderAndWaitsForConfirmation() {
        when(pricing.quote(eq("me@test"), any())).thenReturn(new QuoteResponse("q", "VND",
                new QuoteResponse.PriceTableInfo(7L, "PT", LocalDate.now(), null, 5000),
                new QuoteResponse.Route("A", "B"),
                new QuoteResponse.Weights(new BigDecimal("3"), BigDecimal.ONE, new BigDecimal("3")), 18000,
                List.of(new QuoteResponse.FeeLine("BASE_RATE", "Base rate", "BASE", "FIXED", null, BigDecimal.TEN, 18000),
                        new QuoteResponse.FeeLine("COD_FEE", "COD", "SURCHARGE", "FIXED", null, BigDecimal.TEN, 1500)),
                0, new QuoteResponse.Tax(null, null, null), 19500, List.of()));

        assertThat(service.save("me@test", null, form(), true).waybillNo()).isEqualTo("KG0000000001");

        ShipmentOrder o = savedOrder();
        assertThat(o.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(o.getActualWeightKg()).isEqualByComparingTo("3"); // 2 kiện x 1.5 kg
        assertThat(o.getShippingFee()).isEqualByComparingTo("18000");
        assertThat(o.getSurchargeTotal()).isEqualByComparingTo("1500");
        assertThat(o.getTotalFee()).isEqualByComparingTo("19500");
        assertThat(recorded().getToStatus()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    void draftIsKeptWhenItCannotBePricedButCannotBeSent() {
        quoteFails("WARD_NOT_SERVICEABLE");

        assertThat(service.save("me@test", null, form(), false).pricingProblem()).isEqualTo("problem");
        ShipmentOrder draft = savedOrder();
        assertThat(draft.getStatus()).isEqualTo(OrderStatus.DRAFT);
        assertThat(draft.getPriceTable()).isNull();

        assertThatThrownBy(() -> service.save("me@test", null, form(), true)).isInstanceOf(ApiException.class);
        verifyNoInteractions(events); // chỉ báo Accountant khi thiếu bảng giá
    }

    @Test
    void missingPriceTableIsReportedToAccounting() {
        quoteFails(OrderService.NO_PRICE_TABLE);

        assertThatThrownBy(() -> service.save("me@test", null, form(), true))
                .hasMessageContaining("accounting has been notified");
        verify(events).publishEvent(new OrderService.PriceTableMissing("me@test", 1L));
        verify(orders, never()).save(any());
    }

    @Test
    void senderChangesOnlyOwnDraftAndPendingOrders() {
        ShipmentOrder o = existing(OrderStatus.CONFIRMED);
        assertThatThrownBy(() -> service.cancel("me@test", "KG1", "x")).hasMessageContaining("already confirmed");
        assertThatThrownBy(() -> service.save("me@test", "KG1", form(), false)).hasMessageContaining("already confirmed");

        Customer other = new Customer();
        other.setId(2L);
        o.setStatus(OrderStatus.PENDING);
        o.setCustomer(other);
        assertThatThrownBy(() -> service.cancel("me@test", "KG1", "x")).hasMessageContaining("not found");

        o.setCustomer(customer);
        service.cancel("me@test", "KG1", "Changed my mind");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(recorded().getNote()).isEqualTo("Changed my mind");
    }

    @Test
    void suspendedCustomerCannotCreateOrders() {
        customer.setStatus(CustomerStatus.SUSPENDED);
        assertThatThrownBy(() -> service.save("me@test", null, form(), false)).hasMessageContaining("suspended");
    }

    @Test
    void draftWithPastPickupDateCannotBeSent() {
        existing(OrderStatus.DRAFT).setPickupDate(LocalDate.now().minusDays(1));
        assertThatThrownBy(() -> service.send("me@test", "KG1")).hasMessageContaining("pickup date has passed");
    }

    @Test
    void dispatcherDecidesOnceAndRejectNeedsReason() {
        ShipmentOrder o = existing(OrderStatus.PENDING);
        assertThatThrownBy(() -> service.reject("dsp@test", "KG1", " ")).hasMessageContaining("Reason");
        service.confirm("dsp@test", "KG1");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThatThrownBy(() -> service.reject("dsp@test", "KG1", "late")).hasMessageContaining("no longer waiting");
    }

    private ShipmentOrder existing(OrderStatus status) {
        ShipmentOrder o = new ShipmentOrder();
        o.setId(5L);
        o.setWaybillNo("KG1");
        o.setCustomer(customer);
        o.setStatus(status);
        when(orders.lockByWaybillNo("KG1")).thenReturn(Optional.of(o));
        return o;
    }

    private ShipmentOrder savedOrder() {
        ArgumentCaptor<ShipmentOrder> c = ArgumentCaptor.forClass(ShipmentOrder.class);
        verify(orders).save(c.capture());
        return c.getValue();
    }

    private OrderStatusHistory recorded() {
        ArgumentCaptor<OrderStatusHistory> c = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(history).save(c.capture());
        return c.getValue();
    }

    private void quoteFails(String code) {
        when(pricing.quote(eq("me@test"), any()))
                .thenThrow(new ApiException(code, "problem", HttpStatus.UNPROCESSABLE_ENTITY));
    }

    private static OrderForm form() {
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
