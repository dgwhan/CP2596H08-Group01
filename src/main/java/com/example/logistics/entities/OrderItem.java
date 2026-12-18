package com.example.logistics.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
@Entity
public class OrderItem extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ShipmentOrder order;

    @Column(nullable = false, length = 50)
    private String itemType;

    @Column(length = 255)
    private String description;

    @Column(nullable = false)
    private Integer quantity = 1;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal weightKg;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal lengthCm;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal widthCm;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal heightCm;

    @Column(precision = 18, scale = 2)
    private BigDecimal declaredValue;
}
