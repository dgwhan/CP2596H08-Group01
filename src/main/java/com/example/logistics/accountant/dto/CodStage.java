package com.example.logistics.accountant.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Tiền COD của một đơn đã giao đang ở đâu, theo cách Sender nhìn. */
@Getter
@RequiredArgsConstructor
public enum CodStage {
    WITH_COURIER("With courier"),
    RECEIVED("Received by KARGO"),
    ON_HOLD("On hold"),
    IN_STATEMENT("In a statement"),
    PAID_OUT("Paid to you");

    private final String label;
}
