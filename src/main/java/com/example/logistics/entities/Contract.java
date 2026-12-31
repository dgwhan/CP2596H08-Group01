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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "next_price_table_id")
    private PriceTable nextPriceTable;

    @Column(name = "next_start_date")
    private LocalDate nextStartDate;

    @Column(name = "next_discount_pct", precision = 5, scale = 2)
    private BigDecimal nextDiscountPct;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "next_confirmed_by")
    private UserAccount nextConfirmedBy;

    @Column(name = "next_confirmed_at")
    private Instant nextConfirmedAt;

    @Column(name = "next_document_ref", length = 100)
    private String nextDocumentRef;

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

    /** Contract terms apply only within this interval; a missing price term pauses new orders. */
    public boolean isRunningOn(LocalDate day) {
        return status == ContractStatus.ACTIVE && !day.isBefore(startDate) && (endDate == null || !day.isAfter(endDate));
    }

    public PriceTable priceTableOn(LocalDate day) {
        if (nextConfirmedAt != null && nextPriceTable != null && nextStartDate != null
                && nextDiscountPct != null && !day.isBefore(nextStartDate)) {
            return nextPriceTable;
        }
        return priceTable;
    }

    public BigDecimal discountPctOn(LocalDate day) {
        if (nextConfirmedAt != null && nextDiscountPct != null && nextStartDate != null
                && !day.isBefore(nextStartDate)) {
            return nextDiscountPct;
        }
        return discountPct;
    }

    /** Every signed price interval must cover its assigned portion of the contract. */
    public boolean priceScheduleCovers(LocalDate day) {
        if (!isRunningOn(day)) return false;
        boolean usingNext = nextConfirmedAt != null && nextPriceTable != null && nextStartDate != null
                && !day.isBefore(nextStartDate);
        PriceTable selected = usingNext ? nextPriceTable : priceTable;
        if (selected == null) return false;
        LocalDate intervalStart = usingNext ? nextStartDate : startDate;
        LocalDate intervalEnd = usingNext ? endDate
                : (nextConfirmedAt != null && nextStartDate != null ? nextStartDate.minusDays(1) : endDate);
        if (selected.getEffectiveFrom() == null || selected.getEffectiveFrom().isAfter(intervalStart)) return false;
        if (intervalEnd == null) return selected.getEffectiveTo() == null;
        return selected.getEffectiveTo() == null || !selected.getEffectiveTo().isBefore(intervalEnd);
    }

    public boolean priceScheduleCoversContract() {
        if (nextConfirmedAt == null || nextPriceTable == null || nextStartDate == null) {
            return tableCovers(priceTable, startDate, endDate);
        }
        if (nextStartDate.isBefore(startDate) || (endDate != null && nextStartDate.isAfter(endDate))) return false;
        if (nextStartDate.isAfter(startDate)
                && !tableCovers(priceTable, startDate, nextStartDate.minusDays(1))) return false;
        return tableCovers(nextPriceTable, nextStartDate, endDate);
    }

    private static boolean tableCovers(PriceTable table, LocalDate from, LocalDate to) {
        if (table == null || from == null || table.getEffectiveFrom() == null || table.getEffectiveFrom().isAfter(from)) return false;
        if (to == null) return table.getEffectiveTo() == null;
        return table.getEffectiveTo() == null || !table.getEffectiveTo().isBefore(to);
    }
}
