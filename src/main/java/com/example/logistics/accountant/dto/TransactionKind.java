package com.example.logistics.accountant.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Nhóm giao dịch làm thay đổi số dư COD của Sender. */
@Getter
@RequiredArgsConstructor
public enum TransactionKind {
    COD("COD"),
    FEE("Fees"),
    ADJUSTMENT("Compensation and adjustments"),
    PAYOUT("Paid to you");

    private final String label;
}
