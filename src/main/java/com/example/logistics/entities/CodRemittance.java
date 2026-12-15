package com.example.logistics.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Entity
public class CodRemittance {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private StaffProfile staff;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "received_by")
    private UserAccount receivedBy;

    @Column(nullable = false, unique = true, length = 30)
    private String remittanceNo;

    @Column(nullable = false)
    private LocalDate businessDate;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal expectedTotal;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal receivedTotal;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal diffAmount;

    @Column(nullable = false)
    private Instant receivedAt;
}
