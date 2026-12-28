package com.example.logistics.complaint.service;

import com.example.logistics.common.mail.Mailer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** SND-4: báo kết quả khiếu nại cho Sender. */
@Component
@RequiredArgsConstructor
public class ComplaintMailer {
    private final Mailer mailer;

    @TransactionalEventListener
    public void on(ComplaintResolved e) {
        mailer.send(e.email(), "Your complaint " + e.complaintNo() + " has been resolved",
                "Result: " + e.result() + "\nDetails: " + mailer.link("/complaints/" + e.complaintNo()));
    }
}
