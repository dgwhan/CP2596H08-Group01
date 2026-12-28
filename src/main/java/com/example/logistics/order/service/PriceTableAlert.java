package com.example.logistics.order.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditLogRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.entities.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Báo Accountant khi Sender bị chặn gửi đơn vì không có bảng giá hiệu lực; hiện ở trang /finance trong 7 ngày. */
@Component
@RequiredArgsConstructor
public class PriceTableAlert {
    private static final String ACTION = "PRICE_TABLE_MISSING";

    private final AuditLogRepository logs;
    private final AuditService audit;
    private final UserAccountRepository users;

    // giao dịch gửi đơn đã rollback, nên ghi bằng giao dịch riêng
    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(OrderCreationService.PriceTableMissing e) {
        // mỗi khách một dòng mỗi ngày, import nhiều dòng không báo lặp
        if (logs.existsByActionAndEntityIdAndCreatedAtAfter(ACTION, e.customerId(),
                Instant.now().minus(Duration.ofDays(1)))) return;
        audit.record(users.findByEmailIgnoreCase(e.senderEmail()).orElseThrow(),
                "SENDER_PRICING", e.customerId(), ACTION, null, null);
    }

    public List<AuditLog> recent() {
        return logs.findByActionAndCreatedAtAfterOrderByIdDesc(ACTION, Instant.now().minus(Duration.ofDays(7)));
    }
}
