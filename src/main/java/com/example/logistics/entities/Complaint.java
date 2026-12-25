package com.example.logistics.entities;

import com.example.logistics.entities.enums.ComplaintStatus;
import com.example.logistics.entities.enums.ComplaintType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
public class Complaint {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ShipmentOrder order;

    @ManyToOne(fetch = FetchType.LAZY)
    private Incident incident;

    @ManyToOne(fetch = FetchType.LAZY)
    private UserAccount assignee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private UserAccount createdBy;

    @Column(nullable = false, unique = true, length = 20)
    private String complaintNo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "complaint_type")
    private ComplaintType complaintType;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal claimAmount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "complaint_status")
    private ComplaintStatus status;

    private Instant dueAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
