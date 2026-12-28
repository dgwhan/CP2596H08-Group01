package com.example.logistics.order.service;

import com.example.logistics.entities.OrderChangeRequest;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.ChangeType;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.order.dto.RecipientForm;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DeliveryRequestServiceTest extends OrderServiceFixture {
    private final DeliveryRequestService service = new DeliveryRequestService(orders, items, changes, change, statuses,
            access, senders, users, audit);

    @Test
    void redeliveryIsOnlyForFailedOrdersWithinAWeekAndNeedsNoApproval() {
        ShipmentOrder o = failed();
        LocalDate today = LocalDate.now();
        assertThatThrownBy(() -> service.redeliver("me@test", "KG1", today.minusDays(2), null)).hasMessageContaining("within the next 7");
        assertThatThrownBy(() -> service.redeliver("me@test", "KG1", today.plusDays(9), null)).hasMessageContaining("within the next 7");
        o.setStatus(OrderStatus.IN_TRANSIT);
        assertThatThrownBy(() -> service.redeliver("me@test", "KG1", today, null)).hasMessageContaining("only after a failed delivery");
        o.setStatus(OrderStatus.DELIVERY_FAILED);
        verify(changes, never()).save(any());

        service.redeliver("me@test", "KG1", today, "Call first");
        assertThat(saved().getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.DELIVERY_FAILED);
        assertThat(recorded().getNote()).doesNotContain("Call first"); // hành trình không chép lời nhắn riêng
    }

    @Test
    void recipientChangesOnlyAfterApprovalAndAtTheFeeTheSenderSaw() {
        ShipmentOrder o = failed();
        when(pricing.requote(eq(o), any())).thenReturn(quote(21000));
        RecipientForm f = RecipientForm.of(o);
        f.setReason("New phone");
        assertThatThrownBy(() -> service.changeRecipient("me@test", "KG1", f)).hasMessageContaining("not changed anything");
        f.setRecipientPhone("0999999999");
        f.setCodAmount(new BigDecimal("70000"));
        service.changeRecipient("me@test", "KG1", f);
        OrderChangeRequest r = saved();
        assertThat(r.getStatus()).isEqualTo(RequestStatus.PENDING);
        assertThat(r.getFeeDiff()).isEqualByComparingTo("1000");
        assertThat(o.getRecipientPhone()).isEqualTo("0912345678");

        waiting(r);
        when(pricing.requote(eq(o), any())).thenReturn(quote(25000));
        assertThatThrownBy(() -> service.approve("dsp@test", 9L, null)).hasMessageContaining("fee has changed");
        assertThat(o.getRecipientPhone()).isEqualTo("0912345678");
        when(pricing.requote(eq(o), any())).thenReturn(quote(21000));
        service.approve("dsp@test", 9L, null);
        assertThat(o.getRecipientPhone()).isEqualTo("0999999999");
        assertThat(o.getCodAmount()).isEqualByComparingTo("70000");
        assertThat(o.getTotalFee()).isEqualByComparingTo("21000");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.DELIVERY_FAILED);
        assertThatThrownBy(() -> service.reject("dsp@test", 9L, "late")).hasMessageContaining("already answered");
    }

    @Test
    void earlyReturnWaitsForTheDispatcher() {
        ShipmentOrder o = failed();
        assertThatThrownBy(() -> service.returnEarly("me@test", "KG1", " ")).hasMessageContaining("Reason");
        service.returnEarly("me@test", "KG1", "Buyer cancelled");
        OrderChangeRequest r = saved();
        assertThat(r.getRequestType()).isEqualTo(ChangeType.RETURN);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.DELIVERY_FAILED);
        waiting(r);
        assertThatThrownBy(() -> service.reject("dsp@test", 9L, "")).hasMessageContaining("Reason");
        service.approve("dsp@test", 9L, "ok");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.RETURNING);
        assertThat(r.getDecisionNote()).isEqualTo("ok");
    }

    @Test
    void nothingCanBeAskedOnATripWhileAnotherRequestWaitsOrOnceFinished() {
        ShipmentOrder o = failed();
        when(orders.isInTrip(5L)).thenReturn(true);
        assertThat(service.canRequest(o)).isFalse();
        assertThatThrownBy(() -> service.returnEarly("me@test", "KG1", "x")).hasMessageContaining("already on a trip");
        when(orders.isInTrip(5L)).thenReturn(false);
        when(changes.existsByOrderIdAndStatus(5L, RequestStatus.PENDING)).thenReturn(true);
        assertThatThrownBy(() -> service.returnEarly("me@test", "KG1", "x")).hasMessageContaining("still reviewing");
        when(changes.existsByOrderIdAndStatus(5L, RequestStatus.PENDING)).thenReturn(false);
        for (OrderStatus s : new OrderStatus[]{OrderStatus.CONFIRMED, OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED, OrderStatus.RETURNING}) {
            o.setStatus(s);
            assertThatThrownBy(() -> service.returnEarly("me@test", "KG1", "x")).isInstanceOf(IllegalStateException.class);
        }
        verify(changes, never()).save(any());
    }

    private ShipmentOrder failed() {
        ShipmentOrder o = confirmed();
        o.setStatus(OrderStatus.DELIVERY_FAILED);
        return o;
    }

    private OrderChangeRequest saved() {
        ArgumentCaptor<OrderChangeRequest> c = ArgumentCaptor.forClass(OrderChangeRequest.class);
        verify(changes).save(c.capture());
        c.getValue().setId(9L);
        return c.getValue();
    }

    private void waiting(OrderChangeRequest r) {
        when(changes.waybillNo(9L)).thenReturn(Optional.of("KG1"));
        when(changes.lockById(9L)).thenReturn(Optional.of(r));
    }
}
