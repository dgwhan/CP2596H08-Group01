package com.example.logistics.entities;

import com.example.logistics.entities.enums.CalcType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;

@Getter
@Setter
@Entity
public class Surcharge extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PriceTable priceTable;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "calc_type")
    private CalcType calcType;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal value;

    @Column(length = 20)
    private String conditionType;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;
}
