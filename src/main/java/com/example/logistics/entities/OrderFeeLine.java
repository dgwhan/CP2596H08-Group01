package com.example.logistics.entities;

import com.example.logistics.entities.enums.FeeLineType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;

@Getter
@Setter
@Entity
public class OrderFeeLine {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ShipmentOrder order;

    @ManyToOne(fetch = FetchType.LAZY)
    private Surcharge surcharge;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "fee_line_type")
    private FeeLineType lineType;

    @Column(nullable = false, length = 150)
    private String description;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;
}
