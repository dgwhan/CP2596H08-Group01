package com.example.logistics.entities;

import com.example.logistics.entities.enums.PayrollStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Entity
public class PayrollPeriod {
    @Id
    private Long id;

    @Column(nullable = false, length = 10)
    private String periodType;

    @Column(nullable = false)
    private LocalDate fromDate;

    @Column(nullable = false)
    private LocalDate toDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "payroll_status")
    private PayrollStatus status;

    private Instant closedAt;
}
