package com.example.logistics.entities;

import com.example.logistics.entities.enums.VehicleStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Entity
public class Vehicle extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Hub hub;

    @Column(name = "plate_no")
    private String plateNo;

    @Column(name = "vehicle_type")
    private String vehicleType;

    @Column(name = "required_license_class")
    private String requiredLicenseClass;

    @Column(name = "payload_kg")
    private BigDecimal payloadKg;

    @Column(name = "volume_m3")
    private BigDecimal volumeM3;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(columnDefinition = "vehicle_status")
    private VehicleStatus status;

    @Column(name = "status_note")
    private String statusNote;

    @Column(name = "inspection_expiry")
    private LocalDate inspectionExpiry;

    @Column(name = "insurance_expiry")
    private LocalDate insuranceExpiry;

    public boolean isDocumentExpired() {
        LocalDate today = LocalDate.now();
        return (inspectionExpiry != null && inspectionExpiry.isBefore(today))
                || (insuranceExpiry != null && insuranceExpiry.isBefore(today));
    }

    public boolean isDocumentExpiringSoon() {
        return isDocumentExpiringSoon(30);
    }

    public boolean isDocumentExpiringSoon(int warningDays) {
        LocalDate limit = LocalDate.now().plusDays(Math.max(0, warningDays));
        return !isDocumentExpired()
                && ((inspectionExpiry != null && !inspectionExpiry.isAfter(limit))
                || (insuranceExpiry != null && !insuranceExpiry.isAfter(limit)));
    }
}