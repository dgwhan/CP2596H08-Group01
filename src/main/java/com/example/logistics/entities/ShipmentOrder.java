package com.example.logistics.entities;

import com.example.logistics.entities.enums.FeeSettlement;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.ServiceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Entity
public class ShipmentOrder extends BaseEntity {

    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Contract contract;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PriceTable priceTable;

    @ManyToOne(fetch = FetchType.LAZY)
    private PickupAddress pickupAddress;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private WardCatalog pickupWard;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private WardCatalog deliveryWard;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PricingZone fromZone;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PricingZone toZone;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private UserAccount createdBy;

    @Column(nullable = false, length = 20)
    private String waybillNo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "service_type")
    private ServiceType serviceType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "order_status")
    private OrderStatus status = OrderStatus.PENDING;

    @Column(length = 255)
    private String rejectReason;

    @Column(nullable = false, length = 150)
    private String pickupContact;

    @Column(nullable = false, length = 20)
    private String pickupPhone;

    @Column(nullable = false, length = 255)
    private String pickupAddressLine;

    @Column(nullable = false)
    private LocalDate pickupDate;

    @Column(length = 20)
    private String pickupSlot;

    @Column(nullable = false, length = 150)
    private String recipientName;

    @Column(nullable = false, length = 20)
    private String recipientPhone;

    @Column(nullable = false, length = 255)
    private String deliveryAddressLine;

    @Column(nullable = false)
    private Short packageCount = 1;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal actualWeightKg;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal chargeableWeightKg;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal codAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal shippingFee = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal surchargeTotal = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal totalFee = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "fee_settlement")
    private FeeSettlement feeSettlement;

    @Column(nullable = false)
    private Short failedAttempts = 0;

    private boolean holdFromRecon = false;
}
