package com.example.logistics.order.service;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.order.dto.OrderForm;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrderCreationServiceTest extends OrderServiceFixture {
    @Test
    void sendingPricesTheOrderAndWaitsForConfirmation() {
        when(pricing.quote(eq(customer), any())).thenReturn(quote(19500));

        assertThat(creation.save("me@test", null, form(), true).waybillNo()).isEqualTo("KG0000000001");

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

        assertThat(creation.save("me@test", null, form(), false).pricingProblem()).isEqualTo("problem");
        ShipmentOrder draft = savedOrder();
        assertThat(draft.getStatus()).isEqualTo(OrderStatus.DRAFT);
        assertThat(draft.getPriceTable()).isNull();

        assertThatThrownBy(() -> creation.save("me@test", null, form(), true)).isInstanceOf(ApiException.class);
        verifyNoInteractions(events); // chỉ báo Accountant khi thiếu bảng giá
    }

    @Test
    void missingPriceTableIsReportedToAccounting() {
        quoteFails(OrderCreationService.NO_PRICE_TABLE);

        assertThatThrownBy(() -> creation.save("me@test", null, form(), true))
                .hasMessageContaining("accounting has been notified");
        verify(events).publishEvent(new OrderCreationService.PriceTableMissing("me@test", 1L));
        verify(orders, never()).save(any());
    }

    @Test
    void senderChangesOnlyOwnDraftAndPendingOrders() {
        ShipmentOrder o = existing(OrderStatus.CONFIRMED);
        assertThatThrownBy(() -> creation.save("me@test", "KG1", form(), false)).hasMessageContaining("already confirmed");

        Customer other = new Customer();
        other.setId(2L);
        o.setStatus(OrderStatus.PENDING);
        o.setCustomer(other);
        assertThatThrownBy(() -> change.cancel("me@test", "KG1", "x")).hasMessageContaining("not found");

        o.setCustomer(customer);
        change.cancel("me@test", "KG1", "Changed my mind");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(recorded().getNote()).isEqualTo("Changed my mind");
    }

    @Test
    void suspendedCustomerCannotCreateOrders() {
        customer.setStatus(CustomerStatus.SUSPENDED);
        assertThatThrownBy(() -> creation.save("me@test", null, form(), false)).hasMessageContaining("suspended");
    }

    @Test
    void draftWithPastPickupDateCannotBeSent() {
        existing(OrderStatus.DRAFT).setPickupDate(LocalDate.now().minusDays(1));
        assertThatThrownBy(() -> creation.send("me@test", "KG1")).hasMessageContaining("pickup date has passed");
    }

    @Test
    void oneRecipientCanGetSeveralOrdersWithTheirOwnGoods() {
        when(orders.nextWaybillNo()).thenReturn("KG1", "KG2");
        when(pricing.quote(eq(customer), any())).thenReturn(quote(19500));
        OrderForm f = form();
        f.setCodAmount(new BigDecimal("50000"));
        f.getMore().add(electronics());

        assertThat(creation.saveAll("me@test", f, true)).extracting(OrderCreationService.Saved::waybillNo).containsExactly("KG1", "KG2");

        ArgumentCaptor<ShipmentOrder> saved = ArgumentCaptor.forClass(ShipmentOrder.class);
        verify(orders, times(2)).save(saved.capture());
        ShipmentOrder second = saved.getAllValues().get(1);
        assertThat(second.getRecipientName()).isEqualTo("Binh");
        assertThat(second.getPickupAddressLine()).isEqualTo("1 A");
        assertThat(second.getServiceType()).isEqualTo(ServiceType.EXPRESS);
        assertThat(second.getCodAmount()).isEqualByComparingTo("0"); // không lấy COD của đơn đầu
        assertThat(second.getActualWeightKg()).isEqualByComparingTo("4");
        ArgumentCaptor<OrderItem> goods = ArgumentCaptor.forClass(OrderItem.class);
        verify(items, times(2)).save(goods.capture());
        assertThat(goods.getAllValues()).extracting(OrderItem::getItemType).containsExactly("GENERAL", "ELECTRONICS");
    }

    @Test
    void errorNamesTheOrderThatFailed() {
        when(pricing.quote(eq(customer), any())).thenReturn(quote(19500))
                .thenThrow(new ApiException("NO_MATCHING_RATE", "No rate.", HttpStatus.UNPROCESSABLE_CONTENT));
        OrderForm f = form();
        f.getMore().add(electronics());
        assertThatThrownBy(() -> creation.saveAll("me@test", f, true)).isInstanceOf(ApiException.class).hasMessage("Order 2: No rate.");
    }
}
