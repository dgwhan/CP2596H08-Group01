package com.example.logistics.entities;

import com.example.logistics.entities.enums.CodStatus;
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
public class CodCollection {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ShipmentOrder order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private StaffProfile staff;

    @ManyToOne(fetch = FetchType.LAZY)
    private CodRemittance remittance;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal expectedAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal collectedAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal diffAmount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "cod_status")
    private CodStatus status;

    @Column(nullable = false)
    private Instant collectedAt;
}
