package com.example.logistics.entities;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.springframework.format.annotation.DateTimeFormat;

@Entity
@Table(name = "user_account")
public class UserAccount {
    private Long id;
    private String email;
    private String password;
    private int phone;
    private String role = "SENDER";
    private boolean isActive = true;
    private String lock_reason;
    private DateTimeFormat locked_at;
    private DateTimeFormat last_login_at;
    private int failed_login_count;
    private DateTimeFormat created_at;
    private DateTimeFormat updated_at;

    protected UserAccount() {}

    public UserAccount(
            Long id, String email, String password, int phone, String role,
            boolean isActive, String lock_reason, DateTimeFormat locked_at, DateTimeFormat last_login_at, int failed_login_count, DateTimeFormat created_at, DateTimeFormat updated_at
    ) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.phone = phone;

    }

}
