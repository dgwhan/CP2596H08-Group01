package com.example.logistics.accountant.dto;

import java.time.LocalDate;

public record PayrollMissingWork(Long staffId, String staffEmail, String activityType, Long activityId, LocalDate workDate) {}
