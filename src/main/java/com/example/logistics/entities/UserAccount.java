package com.example.logistics.entities;

import com.example.logistics.entities.enums.UserStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Getter
@Setter
@Entity
public class UserAccount extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "app_id")
    @SequenceGenerator(name = "app_id", sequenceName = "app_id_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Role role;

    @ManyToOne(fetch = FetchType.LAZY)
    private Customer customer;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(length = 20)
    private String phone;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "user_status")
    private UserStatus status = UserStatus.ACTIVE;

    @Column(length = 255)
    private String lockReason;

    private Instant lockedAt;

    private Instant lastLoginAt;

    @Column(nullable = false)
    private Short failedLoginCount = 0;
    private boolean mustChangePassword = false;

    // null = chưa xác thực email; mặc định đã xác thực cho tài khoản do nhân viên tạo
    private Instant emailVerifiedAt = Instant.now();

    @Column(length = 64)
    private String verifyTokenHash;

    private Instant verifyExpiresAt;
}
