package com.example.logistics.accountant.dto;

import com.example.logistics.entities.PayrollLine;

public record PayrollLineDetail(PayrollLine line, long orderCount, long tripCount) {
}
