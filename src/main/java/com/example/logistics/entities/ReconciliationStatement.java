package com.example.logistics.entities;

import com.example.logistics.entities.enums.StatementStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Entity
public class ReconciliationStatement {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Contract contract;

    @ManyToOne(fetch = FetchType.LAZY)
    private BankAccount bankAccount;

    @Column(nullable = false)
    private LocalDate periodFrom;

    @Column(nullable = false)
    private LocalDate periodTo;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal totalCod;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal totalFee;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal netPayable;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "statement_status")
    private StatementStatus status;

    private Instant sentAt;
    private Instant closedAt;
    private Instant paidAt;

    @Column(length = 50)
    private String transferRef;
}
