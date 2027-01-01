package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.CodStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record MyCodRow(Long id, String waybillNo, String recipientName, CodStatus status,
                       BigDecimal expectedAmount, BigDecimal collectedAmount, BigDecimal diffAmount,
                       Instant collectedAt) {}
