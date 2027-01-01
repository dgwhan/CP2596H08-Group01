package com.example.logistics.accountant.dto;

import com.example.logistics.entities.enums.ItemType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record MyPayslipItems(List<Row> content, int number, int size, long totalElements, int totalPages) {
    public record Row(Long id, ItemType type, String reference, LocalDate policyFrom,
                      BigDecimal amount, BigDecimal contribution) {}
}
