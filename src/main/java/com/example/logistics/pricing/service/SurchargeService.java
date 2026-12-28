package com.example.logistics.pricing.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.Surcharge;
import com.example.logistics.entities.enums.CalcType;
import com.example.logistics.entities.enums.SurchargeCondition;
import com.example.logistics.pricing.repository.SurchargeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

//scope acc-01: manage surcharge and condition_type includes price table
@Service
public class SurchargeService {
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_]{2,30}$");
    private static final BigDecimal MAX_PERCENT = BigDecimal.valueOf(100);

    private final SurchargeRepository surchargeRepository;
    private final PriceTableService priceTableService;

    public SurchargeService(SurchargeRepository surchargeRepository, PriceTableService priceTableService) {
        this.surchargeRepository = surchargeRepository;
        this.priceTableService = priceTableService;
    }

    @Transactional(readOnly = true)
    public List<Surcharge> listByTable(Long priceTableId) {
        return surchargeRepository.findByPriceTableIdOrderByCodeAsc(priceTableId);
    }

    /**
     * Calculates active surcharges on the pre-surcharge shipping fee. COD percentage
     * surcharges use the COD amount as their basis; all other percentage surcharges
     * use the shipping fee (base rate plus any per-kg excess).
     */
    @Transactional(readOnly = true)
    public BigDecimal calculateTotal(Long priceTableId, BigDecimal shippingFee, BigDecimal codAmount,
                                     Set<SurchargeCondition> orderConditions) {
        requireNonNegative(shippingFee, "Shipping fee");
        requireNonNegative(codAmount, "COD amount");
        Set<SurchargeCondition> conditions = orderConditions == null ? Set.of() : orderConditions;

        BigDecimal total = BigDecimal.ZERO;
        for (Surcharge surcharge : surchargeRepository
                .findByPriceTableIdAndIsActiveTrueOrderByCode(priceTableId)) {
            SurchargeCondition condition = parseCondition(surcharge.getConditionType());
            if (!applies(condition, codAmount, conditions)) continue;

            BigDecimal amount = surcharge.getValue();
            if (surcharge.getCalcType() == CalcType.PERCENT) {
                BigDecimal basis = condition == SurchargeCondition.COD ? codAmount : shippingFee;
                amount = basis.multiply(surcharge.getValue())
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            } else {
                amount = amount.setScale(2, RoundingMode.HALF_UP);
            }
            total = total.add(amount);
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private boolean applies(SurchargeCondition condition, BigDecimal codAmount,
                            Set<SurchargeCondition> orderConditions) {
        if (condition == SurchargeCondition.ALWAYS) return true;
        if (condition == SurchargeCondition.COD) return codAmount.signum() > 0;
        return orderConditions.contains(condition);
    }

    private SurchargeCondition parseCondition(String condition) {
        if (condition == null || condition.isBlank()) return SurchargeCondition.ALWAYS;
        return SurchargeCondition.valueOf(condition.trim().toUpperCase(Locale.ROOT));
    }

    private void requireNonNegative(BigDecimal amount, String label) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException(label + " must be zero or greater");
        }
    }

    @Transactional(readOnly = true)
    public Surcharge getById(Long priceTableId, Long id) {
        Surcharge s = surchargeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Surcharge not found: " + id));
        if (!s.getPriceTable().getId().equals(priceTableId)) {
            throw new IllegalArgumentException("Surcharge does not belong to this table");
        }
        return s;
    }

    @Transactional
    public Surcharge create(Long priceTableId, String code, String name, CalcType calcType,
                            BigDecimal value, String conditionType) {
        PriceTable table = priceTableService.getById(priceTableId);
        priceTableService.requireDraft(table);

        String normCode = code == null ? "" : code.trim().toUpperCase();
        if (!CODE_PATTERN.matcher(normCode).matches()) {
            throw new IllegalArgumentException("Code must be 2-30 characters: A-Z, 0-9 or underscore");
        }
        if (surchargeRepository.existsByPriceTableIdAndCodeIgnoreCase(priceTableId, normCode)) {
            throw new IllegalArgumentException("Surcharge code already exists in this price table: " + normCode);
        }

        Surcharge s = new Surcharge();
        s.setPriceTable(table);
        s.setCode(normCode);
        apply(s, name, calcType, value, conditionType);
        return surchargeRepository.save(s);
    }

    @Transactional
    public Surcharge update(Long priceTableId, Long id, String name, CalcType calcType,
                            BigDecimal value, String conditionType) {
        priceTableService.requireDraft(priceTableService.getById(priceTableId));
        Surcharge s = getById(priceTableId, id);
        apply(s, name, calcType, value, conditionType);
        return surchargeRepository.save(s);
    }

    @Transactional
    public void toggleActive(Long priceTableId, Long id) {
        priceTableService.requireDraft(priceTableService.getById(priceTableId));
        Surcharge s = getById(priceTableId, id);
        s.setActive(!s.isActive());
    }

    @Transactional
    public void delete(Long priceTableId, Long id) {
        priceTableService.requireDraft(priceTableService.getById(priceTableId));
        surchargeRepository.delete(getById(priceTableId, id));
    }

    /**
     * Kiểm tra tính hợp lệ và gán dữ liệu vào đối tượng Surcharge trước khi lưu xuống database.
     */
    private void apply(Surcharge s, String name, CalcType calcType, BigDecimal value, String conditionType) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty() || n.length() > 100) {
            throw new IllegalArgumentException("Name is required (max 100 characters)");
        }
        if (calcType == null) {
            throw new IllegalArgumentException("Calculation type is required");
        }
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Value must be greater than 0");
        }
        if (calcType == CalcType.PERCENT && value.compareTo(MAX_PERCENT) > 0) {
            throw new IllegalArgumentException("Percentage value cannot exceed 100");
        }

        Forms.number(value, 12, 4, "Value");

        s.setName(n);
        s.setCalcType(calcType);
        s.setValue(value);
        s.setConditionType(normalizeCondition(conditionType));
    }

    private static String normalizeCondition(String raw) {
        if (raw == null || raw.isBlank()) return SurchargeCondition.ALWAYS.name();
        try {
            return SurchargeCondition.valueOf(raw.trim().toUpperCase()).name();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown condition type: " + raw);
        }
    }
}
