package com.example.logistics.fleet.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountRequestServiceTest {

    @Mock JdbcTemplate jdbc;
    AccountRequestService service;

    @BeforeEach
    void setUp() {
        service = new AccountRequestService(jdbc);
    }

    @Test
    void requestAccountNotifiesActiveAdmins() {
        Map<String, Object> row = new java.util.HashMap<>();
        row.put("employee_code", "DRV-010");
        row.put("full_name", "Nguyen Van A");
        row.put("staff_type", "DRIVER");
        row.put("status", "ACTIVE");
        row.put("user_id", null);

        when(jdbc.queryForList(contains("FROM staff_profile"), eq(10L))).thenReturn(List.of(row));
        when(jdbc.queryForList(contains("FROM user_notification"), eq(Long.class))).thenReturn(List.of());
        when(jdbc.update(contains("INSERT INTO user_notification"), eq(10L), contains("DRV-010"))).thenReturn(1);

        service.request(10L);

        verify(jdbc).update(contains("INSERT INTO user_notification"), eq(10L),
                eq("Dispatcher requests a login account for DRV-010 Nguyen Van A (Driver)"));
    }

    @Test
    void rejectInactiveAlreadyLinkedAndDuplicateRequests() {
        Map<String, Object> inactive = new java.util.HashMap<>();
        inactive.put("status", "INACTIVE");
        inactive.put("user_id", null);
        when(jdbc.queryForList(contains("FROM staff_profile"), eq(11L))).thenReturn(List.of(inactive));

        assertThatThrownBy(() -> service.request(11L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("inactive");

        Map<String, Object> linked = new java.util.HashMap<>();
        linked.put("status", "ACTIVE");
        linked.put("user_id", 99L);
        when(jdbc.queryForList(contains("FROM staff_profile"), eq(12L))).thenReturn(List.of(linked));

        assertThatThrownBy(() -> service.request(12L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already has an account");

        Map<String, Object> valid = new java.util.HashMap<>();
        valid.put("status", "ACTIVE");
        valid.put("user_id", null);
        when(jdbc.queryForList(contains("FROM staff_profile"), eq(13L))).thenReturn(List.of(valid));
        when(jdbc.queryForList(contains("FROM user_notification"), eq(Long.class))).thenReturn(List.of(13L));

        assertThatThrownBy(() -> service.request(13L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already sent");
    }
}
