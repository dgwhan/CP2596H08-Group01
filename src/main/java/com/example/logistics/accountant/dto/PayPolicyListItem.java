package com.example.logistics.accountant.dto;

import com.example.logistics.entities.PayPolicy;

import java.math.BigDecimal;
import java.util.List;

public record PayPolicyListItem(PayPolicy policy, boolean inUse, PolicyEffectivity effectivity,
                                String bonusSummary, String allowanceSummary, String penaltySummary,
                                String bonusListValue, String allowanceListValue, String adjustmentCount,
                                boolean referenced, boolean editable, boolean deletable,
                                String bonusCondition, BigDecimal bonusAmount,
                                String allowanceType, BigDecimal allowanceAmount,
                                List<PayPolicyAdjustmentRow> adjustments) {
}
