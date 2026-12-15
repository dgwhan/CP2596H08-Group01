package com.example.logistics.entities;

import com.example.logistics.entities.enums.NotifyStatus;
import com.example.logistics.entities.enums.OrderStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Getter
@Setter
@Entity
public class Notification {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private ShipmentOrder order;

    @Column(nullable = false, length = 10)
    private String recipientType;

    @Column(nullable = false, length = 10)
    private String channel;

    @Column(length = 150)
    private String recipientEmail;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "order_status")
    private OrderStatus eventStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "notify_status")
    private NotifyStatus status;

    @Column(nullable = false)
    private Short retryCount;

    private Instant sentAt;
}
