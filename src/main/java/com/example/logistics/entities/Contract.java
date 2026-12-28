package com.example.logistics.entities;

import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.BillingCycle;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.time.LocalDate;
import java.math.BigDecimal;

@Getter
@Setter
@Entity
public class Contract extends BaseEntity {

    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    private PriceTable priceTable;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private UserAccount createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private UserAccount reviewedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private UserAccount approvedBy;

    @Column(nullable = false, length = 30)
    private String contractNo;

    @Column(nullable = false)
    private LocalDate startDate;

    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "contract_status")
    private ContractStatus status = ContractStatus.DRAFT;

    private Instant signedAt;

    @Column(length = 500)
    private String note;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal discountPct;

    @Column(nullable = false, length = 150)
    private String contactEmail;

    @Column(nullable = false)
    private Short paymentTermDays;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "billing_cycle")
    private BillingCycle billingCycle;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "billing_cycle")
    private BillingCycle reconCycle;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal creditLimit;

    @Column(precision = 18, scale = 2)
    private BigDecimal codLimitPerOrder;

    @Column(nullable = false)
    private Short complaintDeadlineDays;

    /** Hiệu lực và ngày này nằm trong thời hạn. Hết hạn thì khách quay về bảng giá công khai, mất trả sau. */
    public boolean isRunningOn(LocalDate day) {
        return status == ContractStatus.ACTIVE && !day.isBefore(startDate) && (endDate == null || !day.isAfter(endDate));
    }
}
