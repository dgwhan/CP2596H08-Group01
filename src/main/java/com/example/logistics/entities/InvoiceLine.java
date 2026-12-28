package com.example.logistics.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
@Entity
public class InvoiceLine {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ShipmentOrder order;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal feeAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal surchargeAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal discountAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal lineTotal;
}
