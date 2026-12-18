package com.example.logistics.sender.dto;

import com.example.logistics.entities.enums.ChangeType;
import com.example.logistics.entities.enums.RequestStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record OrderChangeRequestDto(Long requestId, String shipmentCode, ChangeType requestType,
                                    RequestStatus status, String reason, Map<String, Object> changes,
                                    BigDecimal feeDiffVnd, String decisionNote,
                                    Instant requestedAt, Instant decidedAt) {}
