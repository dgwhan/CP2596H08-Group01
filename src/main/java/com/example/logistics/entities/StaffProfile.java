package com.example.logistics.entities;

import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;

@Getter
@Setter
@Entity
public class StaffProfile extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    private UserAccount user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Hub hub;

    private String employeeCode;
    private String fullName;
    private String phone;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "staff_type")
    private StaffType staffType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(columnDefinition = "staff_status")
    private StaffStatus status = StaffStatus.ACTIVE;

    private String statusNote;
    private String licenseNo;
    private String licenseClass;
    private LocalDate licenseExpiry;
    private Short dailyCapacity;
    private String vehicleType;

    @Column(name = "employment_start_date")
    private LocalDate employmentStartDate;

    public boolean isLicenseExpired() {
        return licenseExpiry != null && licenseExpiry.isBefore(LocalDate.now());
    }

    public boolean isLicenseExpiringSoon() {
        return isLicenseExpiringSoon(30);
    }

    public boolean isLicenseExpiringSoon(int warningDays) {
        return !isLicenseExpired() && licenseExpiry != null
                && !licenseExpiry.isAfter(LocalDate.now().plusDays(Math.max(0, warningDays)));
    }
}
