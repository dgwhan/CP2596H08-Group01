package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.mail.Mailer;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import static org.mockito.Mockito.*;

class ReturnStatusTest {
    @Test
    void returnTransitionsNotifyTheSender() {
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        OrderStatusService service = new OrderStatusService(mock(ShipmentOrderRepository.class),
                mock(OrderStatusHistoryRepository.class), mock(UserAccountRepository.class), events);
        Customer customer = new Customer();
        customer.setEmail("sender@example.com");
        ShipmentOrder order = new ShipmentOrder();
        order.setCustomer(customer);
        order.setWaybillNo("KG1");
        order.setStatus(OrderStatus.OUT_FOR_DELIVERY);
        UserAccount actor = new UserAccount();

        service.move(order, OrderStatus.RETURNING, actor, null);
        service.move(order, OrderStatus.RETURNED, actor, null);
        verify(events).publishEvent(new ReturnStatusChanged("KG1", "sender@example.com", OrderStatus.RETURNING));
        verify(events).publishEvent(new ReturnStatusChanged("KG1", "sender@example.com", OrderStatus.RETURNED));
    }

    @Test
    void mailUsesTheReturnStatus() {
        Mailer mailer = mock(Mailer.class);
        new ReturnStatusMailer(mailer).on(new ReturnStatusChanged("KG1", "sender@example.com", OrderStatus.RETURNED));
        verify(mailer).send(eq("sender@example.com"), contains("KG1"), contains("returned"));
    }
}
