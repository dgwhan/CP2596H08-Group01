package com.example.logistics.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

@Getter
@Setter
@Entity
public class IncidentAction {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Incident incident;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "performed_by")
    private StaffProfile performedBy;

    @Column(nullable = false, length = 30)
    private String actionType;

    @Column(length = 255)
    private String note;

    @Column(nullable = false)
    private Instant performedAt;
}
