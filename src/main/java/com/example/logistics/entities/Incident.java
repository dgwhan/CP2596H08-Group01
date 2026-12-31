package com.example.logistics.entities;

import com.example.logistics.entities.enums.FaultKind;
import com.example.logistics.entities.enums.IncidentSeverity;
import com.example.logistics.entities.enums.IncidentStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Getter
@Setter
@Entity
public class Incident {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private ShipmentOrder order;

    @ManyToOne(fetch = FetchType.LAZY)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY)
    private StaffProfile assignee;

    @Column(nullable = false, unique = true, length = 20)
    private String incidentNo;

    @Column(nullable = false, length = 30)
    private String incidentType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "incident_severity")
    private IncidentSeverity severity;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "incident_status")
    private IncidentStatus status;

    @Column(nullable = false, length = 500)
    private String description;

    private Instant dueAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(length = 255)
    private String rootCause;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(columnDefinition = "fault_kind")
    private FaultKind faultKind;

    private Instant closedAt;
}
