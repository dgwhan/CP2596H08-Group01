package com.example.logistics.accountant.dto;

import com.example.logistics.entities.ReconciliationStatement;
import com.example.logistics.entities.enums.StatementStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

public record StatementListRow(Long id, String statementNo, Long customerId, String customerCode,
                               String customerName, String contractNo, LocalDate periodFrom,
                               LocalDate periodTo, BigDecimal netPayable, StatementStatus status) {
    public static StatementListRow from(ReconciliationStatement statement) {
        return new StatementListRow(statement.getId(), no(statement.getId()), statement.getCustomer().getId(),
                statement.getCustomer().getCode(), statement.getCustomer().getName(), statement.getContract().getContractNo(),
                statement.getPeriodFrom(), statement.getPeriodTo(), statement.getNetPayable(), statement.getStatus());
    }
    public static String no(Long id) { return "DS-" + String.format(java.util.Locale.ROOT, "%04d", id); }
}
