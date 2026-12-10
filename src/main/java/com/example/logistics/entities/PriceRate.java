package com.example.logistics.entities;

import com.example.logistics.entities.enums.ServiceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;

@Getter
@Setter
@Entity
public class PriceRate extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PriceTable priceTable;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PricingZone fromZone;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PricingZone toZone;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "service_type")
    private ServiceType serviceType;

    @Column(nullable = false, precision = 8, scale = 3)
    private BigDecimal weightFromKg;

    @Column(nullable = false, precision = 8, scale = 3)
    private BigDecimal weightToKg;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal basePrice;

    @Column(precision = 18, scale = 2)
    private BigDecimal extraPricePerKg;
}
