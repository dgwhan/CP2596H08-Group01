package com.example.logistics.order.service;

import com.example.logistics.common.mail.Mailer;
import com.example.logistics.entities.enums.OrderStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReturnStatusMailer {
    private final Mailer mailer;

    @TransactionalEventListener
    public void on(ReturnStatusChanged event) {
        if (event.senderEmail() == null || event.senderEmail().isBlank()) {
            log.warn("No sender email for return of {}", event.waybillNo());
            return;
        }
        String status = event.status() == OrderStatus.RETURNED
                ? "Your parcel has been returned to you."
                : "Your parcel is being returned to the pickup address.";
        mailer.send(event.senderEmail(), "KARGO · " + event.waybillNo() + " · Return update",
                "Waybill " + event.waybillNo() + "\n" + status);
    }
}
