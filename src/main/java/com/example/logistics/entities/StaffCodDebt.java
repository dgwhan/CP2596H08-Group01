package com.example.logistics.entities;

import com.example.logistics.entities.enums.DebtStatus;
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
public class StaffCodDebt {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private StaffProfile staff;

    @ManyToOne(fetch = FetchType.LAZY)
    private CodRemittance remittance;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal remaining;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "debt_status")
    private DebtStatus status;

    @Column(nullable = false)
    private Instant createdAt;
}
