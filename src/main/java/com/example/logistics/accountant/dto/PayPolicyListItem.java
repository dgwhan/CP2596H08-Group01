package com.example.logistics.accountant.dto;

import com.example.logistics.entities.PayPolicy;

public record PayPolicyListItem(PayPolicy policy, boolean inUse, PolicyEffectivity effectivity,
                                String bonusSummary, String allowanceSummary, String penaltySummary,
                                String bonusListValue, String allowanceListValue, String adjustmentCount,
                                boolean referenced, boolean editable, boolean deletable) {
}
