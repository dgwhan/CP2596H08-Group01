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
    @SequenceGenerator(
            name = "app_id",
            sequenceName = "app_id_seq",
            allocationSize = 1
    )
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hub_id")
    private Hub hub;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id")
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "primary_staff_id")
    private StaffProfile primaryStaff;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assistant_staff_id")
    private StaffProfile assistantStaff;

    @Column(name = "trip_code", length = 30)
    private String tripCode;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "trip_type", nullable = false, columnDefinition = "trip_type")
    private TripType tripType = TripType.DELIVERY;

    @Column(name = "trip_date")
    private LocalDate tripDate;

    @Column(name = "shift_code", length = 10)
    private String shiftCode;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "status", nullable = false, columnDefinition = "trip_status")
    private TripStatus status = TripStatus.DRAFT;

    @Column(name = "note", length = 255)
    private String note;

    // SCRUM-102: Phản hồi của Driver và Delivery
    @Column(name = "primary_staff_response", nullable = false, length = 20)
    private String primaryStaffResponse = "PENDING";

    @Column(name = "assistant_staff_response", nullable = false, length = 20)
    private String assistantStaffResponse = "PENDING";

    @Column(name = "primary_staff_reject_reason", length = 255)
    private String primaryStaffRejectReason;

    @Column(name = "assistant_staff_reject_reason", length = 255)
    private String assistantStaffRejectReason;

    public boolean hasCrew(StaffProfile s) {
        return primaryStaff != null && primaryStaff.getId().equals(s.getId())
                || assistantStaff != null && assistantStaff.getId().equals(s.getId());
    }
}
