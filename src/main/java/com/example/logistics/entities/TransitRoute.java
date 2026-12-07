package com.example.logistics.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
@Entity
public class TransitRoute extends BaseEntity {

    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private NetworkVersion networkVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Hub fromHub;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Hub toHub;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal distanceKm;

    @Column(nullable = false)
    private Integer estMinutes;

    private boolean isActive = true;
}
