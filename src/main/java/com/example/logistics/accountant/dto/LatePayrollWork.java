package com.example.logistics.accountant.dto;

import java.time.Instant;
import java.time.LocalDate;

public record LatePayrollWork(Long sourcePeriodId, Long staffId, String staffEmail,
                              String activityType, Long activityId, LocalDate workDate,
                              Instant recordedAt) {}
