package com.example.logistics.pricing.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.PricingZone;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.pricing.repository.PricingZoneRepository;
import com.example.logistics.pricing.repository.PriceRateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class PriceRateService {

    private final PriceRateRepository rates;
    private final PricingZoneRepository zones;
    private final PriceTableService tables;

    public PriceRateService(PriceRateRepository rates, PricingZoneRepository zones, PriceTableService tables) {
        this.rates = rates;
        this.zones = zones;
        this.tables = tables;
    }

    @Transactional(readOnly = true)
    public List<PriceRate> listByTable(Long priceTableId) {
        return rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(priceTableId);
    }

    @Transactional(readOnly = true)
    public PriceRate getById(Long priceTableId, Long rateId) {
        PriceRate r = rates.findById(rateId)
                .orElseThrow(() -> new IllegalArgumentException("Rate not found: " + rateId));
        if (!r.getPriceTable().getId().equals(priceTableId)) {
            throw new IllegalArgumentException("Rate does not belong to this table");
        }
        return r;
    }

    @Transactional
    public PriceRate create(Long priceTableId, Long fromZoneId, Long toZoneId, ServiceType serviceType,
                            BigDecimal weightFrom, BigDecimal weightTo, BigDecimal basePrice, BigDecimal extraPerKg) {
        return saveInternal(priceTableId, null, fromZoneId, toZoneId, serviceType, weightFrom, weightTo, basePrice, extraPerKg);
    }

    @Transactional
    public PriceRate update(Long priceTableId, Long rateId, Long fromZoneId, Long toZoneId, ServiceType serviceType,
                            BigDecimal weightFrom, BigDecimal weightTo, BigDecimal basePrice, BigDecimal extraPerKg) {
        if (rateId == null) throw new IllegalArgumentException("Rate id is required for update");
        return saveInternal(priceTableId, rateId, fromZoneId, toZoneId, serviceType, weightFrom, weightTo, basePrice, extraPerKg);
    }

    private PriceRate saveInternal(Long priceTableId, Long rateId, Long fromZoneId, Long toZoneId, ServiceType serviceType,
                                   BigDecimal weightFrom, BigDecimal weightTo, BigDecimal basePrice, BigDecimal extraPerKg) {
        // Lấy object PriceTable và kiểm tra trạng thái DRAFT
        PriceTable table = tables.getById(priceTableId);
        tables.requireDraft(table);

        // Lấy object PricingZone thay vì chỉ kiểm tra tồn tại
        PricingZone fromZone = zones.findById(fromZoneId)
                .orElseThrow(() -> new IllegalArgumentException("From zone not found"));
        PricingZone toZone = zones.findById(toZoneId)
                .orElseThrow(() -> new IllegalArgumentException("To zone not found"));

        if (serviceType == null) throw new IllegalArgumentException("Service type is required");
        validateValues(weightFrom, weightTo, basePrice, extraPerKg);

        PriceRate r;
        if (rateId == null) {
            r = new PriceRate();
            r.setPriceTable(table);
        } else {
            r = getById(priceTableId, rateId);
        }

        ensureNoOverlap(priceTableId, rateId, fromZoneId, toZoneId, serviceType, weightFrom, weightTo);

        // Gán object PricingZone
        r.setFromZone(fromZone);
        r.setToZone(toZone);
        r.setServiceType(serviceType);
        r.setWeightFromKg(weightFrom);
        r.setWeightToKg(weightTo);
        r.setBasePrice(basePrice);
        r.setExtraPricePerKg(extraPerKg);
        return rates.save(r);
    }

    private void ensureNoOverlap(Long priceTableId, Long rateId, Long fromZoneId, Long toZoneId,
                                 ServiceType serviceType, BigDecimal weightFrom, BigDecimal weightTo) {
        for (PriceRate existing : rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(priceTableId)) {
            if (rateId != null && rateId.equals(existing.getId())) continue;
            if (!existing.getFromZone().getId().equals(fromZoneId)) continue;
            if (!existing.getToZone().getId().equals(toZoneId)) continue;
            if (existing.getServiceType() != serviceType) continue;
            if (overlaps(weightFrom, weightTo, existing.getWeightFromKg(), existing.getWeightToKg())) {
                throw new IllegalArgumentException("Weight range overlaps with an existing rate");
            }
        }
    }

    @Transactional
    public void delete(Long priceTableId, Long rateId) {
        tables.requireDraft(tables.getById(priceTableId));
        PriceRate r = getById(priceTableId, rateId);
        rates.delete(r);
    }

    public static void validateValues(BigDecimal from, BigDecimal to, BigDecimal base, BigDecimal extra) {
        if (from == null || from.signum() < 0) throw new IllegalArgumentException("weightFromKg must be >= 0");
        if (to == null || to.compareTo(from) <= 0) throw new IllegalArgumentException("weightToKg must be greater than weightFromKg");
        if (base == null || base.signum() <= 0) throw new IllegalArgumentException("basePrice must be > 0"); // khớp ck_price_rate_price
        if (extra != null && extra.signum() < 0) throw new IllegalArgumentException("extraPricePerKg must be >= 0");
        Forms.number(from, 5, 3, "Weight from");
        Forms.number(to, 5, 3, "Weight to");
        Forms.number(base, 12, 2, "Base price");
        if (extra != null) Forms.number(extra, 12, 2, "Extra price per kg");
    }

    /** a.from < b.to && b.from < a.to */
    public static boolean overlaps(BigDecimal aFrom, BigDecimal aTo, BigDecimal bFrom, BigDecimal bTo) {
        return aFrom.compareTo(bTo) < 0 && bFrom.compareTo(aTo) < 0;
    }
}