package com.example.logistics.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
public class PayrollLine {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PayrollPeriod period;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private StaffProfile staff;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PayPolicy payPolicy;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal orderAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal tripAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal bonusAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal allowanceAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal penaltyAmount;

    // TODO: stays zero until the COD API exists; then deduct from staff_cod_debt.
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal codDebtDeduct;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal netPay;

    private Instant paidAt;

    @Column(length = 20)
    private String paymentMethod; // CASH or BANK_TRANSFER

    @Column(length = 50)
    private String paymentRef;
}