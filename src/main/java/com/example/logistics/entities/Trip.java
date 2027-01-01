package com.example.logistics.entities;

import com.example.logistics.entities.enums.TripStatus;
import com.example.logistics.entities.enums.TripType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;

@Getter
@Setter
@Entity
public class Trip extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private Hub hub;

    @ManyToOne(fetch = FetchType.LAZY)
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY)
    private StaffProfile primaryStaff;

    @ManyToOne(fetch = FetchType.LAZY)
    private StaffProfile assistantStaff;

    @Column(length = 30)
    private String tripCode;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "trip_type")
    private TripType tripType;

    private LocalDate tripDate;

    // mã ca của DSP-2: MORNING, AFTERNOON, NIGHT
    @Column(length = 10)
    private String shiftCode;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "trip_status")
    private TripStatus status;

    @Column(length = 255)
    private String note;

    @Column(name = "primary_staff_response", nullable = false, length = 20)
    private String primaryStaffResponse = "PENDING";

    @Column(name = "assistant_staff_response", nullable = false, length = 20)
    private String assistantStaffResponse = "PENDING";

    @Column(name = "primary_staff_reject_reason", length = 255)
    private String primaryStaffRejectReason;

    @Column(name = "assistant_staff_reject_reason", length = 255)
    private String assistantStaffRejectReason;

    public boolean hasCrew(StaffProfile s) {
        return (primaryStaff != null && primaryStaff.getId().equals(s.getId()))
                || (assistantStaff != null && assistantStaff.getId().equals(s.getId()));
    }
}
