package com.example.logistics.complaint.dto;

import com.example.logistics.entities.Complaint;
import com.example.logistics.entities.ComplaintEvidence;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Khiếu nại kèm tệp và kết quả. {@code resolvedAt} null khi chưa giải quyết. */
public record ComplaintView(Complaint complaint, List<ComplaintEvidence> files, LocalDateTime createdAt,
                            LocalDateTime resolvedAt, BigDecimal approvedAmount, String rejectReason) {}
