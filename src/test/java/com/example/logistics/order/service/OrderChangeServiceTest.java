package com.example.logistics.order.service;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.order.dto.OrderForm;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderChangeServiceTest extends OrderServiceFixture {
    @Test
    void confirmedOrderIsChangedAtOnceWithFeesAndHistory() {
        ShipmentOrder o = confirmed();
        when(pricing.requote(eq(o), any())).thenReturn(quote(21000));
        OrderForm f = OrderForm.of(o, items.findFirstByOrderIdOrderById(5L).orElseThrow());
        f.setRecipientName("Chi");
        f.setPickupAddressLine("Another pickup"); // client không được đổi nơi lấy hàng

        OrderChangeService.ChangePreview p = change.previewChange("me@test", "KG1", f);
        assertThat(p.fields()).containsExactly(new OrderChangeService.FieldChange("Recipient name", "Binh", "Chi"));
        assertThat(p.fees()).extracting(OrderChangeService.FeeChange::name).containsExactly("Base rate", "Old fee", "COD");
        assertThat(p.fees().get(1).after()).isEqualByComparingTo("0");
        assertThat(o.getRecipientName()).isEqualTo("Binh"); // xem trước không đổi đơn
        verify(changes, never()).save(any());

        assertThatThrownBy(() -> change.change("me@test", "KG1", f, " ")).hasMessageContaining("Reason");
        change.change("me@test", "KG1", f, "Wrong name");

        assertThat(o.getRecipientName()).isEqualTo("Chi");
        assertThat(o.getPickupAddressLine()).isEqualTo("1 A");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(o.getTotalFee()).isEqualByComparingTo("21000");
        verify(fees).deleteByOrderId(5L);
        ArgumentCaptor<OrderChangeRequest> c = ArgumentCaptor.forClass(OrderChangeRequest.class);
        verify(changes).save(c.capture());
        assertThat(c.getValue().getReason()).isEqualTo("Wrong name");
        assertThat(c.getValue().getFeeDiff()).isEqualByComparingTo("1000");
        assertThat(c.getValue().getChangeDetail()).containsKeys("fields", "oldFee", "newFee");
    }

    @Test
    void changeNeedsADifferenceAndAValidQuote() {
        ShipmentOrder o = confirmed();
        OrderForm f = OrderForm.of(o, items.findFirstByOrderIdOrderById(5L).orElseThrow());
        assertThatThrownBy(() -> change.change("me@test", "KG1", f, "x")).hasMessageContaining("not changed anything");

        f.setCodAmount(new BigDecimal("5000"));
        when(pricing.requote(eq(o), any()))
                .thenThrow(new ApiException("COD_LIMIT_EXCEEDED", "over", HttpStatus.UNPROCESSABLE_ENTITY));
        assertThatThrownBy(() -> change.change("me@test", "KG1", f, "x")).isInstanceOf(ApiException.class);
        assertThat(o.getCodAmount()).isEqualByComparingTo("0");
        verify(changes, never()).save(any());
    }

    @Test
    void orderInATripOrLaterIsNeitherChangedNorCancelled() {
        ShipmentOrder o = confirmed();
        when(orders.isInTrip(5L)).thenReturn(true);
        assertThatThrownBy(() -> change.change("me@test", "KG1", form(), "x")).hasMessageContaining("contact KARGO");
        assertThatThrownBy(() -> change.cancel("me@test", "KG1", "x")).hasMessageContaining("contact KARGO");

        when(orders.isInTrip(5L)).thenReturn(false);
        o.setStatus(OrderStatus.PICKED_UP);
        assertThatThrownBy(() -> change.change("me@test", "KG1", form(), "x")).hasMessageContaining("contact KARGO");
        assertThatThrownBy(() -> change.cancel("me@test", "KG1", "x")).hasMessageContaining("contact KARGO");

        o.setStatus(OrderStatus.CONFIRMED);
        change.cancel("me@test", "KG1", "Not needed");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        verify(audit).record(any(), eq("ORDER"), eq(5L), eq("CANCEL"), any(), any());
    }
}
