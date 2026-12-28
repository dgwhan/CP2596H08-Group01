package com.example.logistics.pricing.service;

import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.pricing.repository.PriceRateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class PriceTableService {

    private final PriceTableRepository tables;
    private final PriceRateRepository rates;
    private final SurchargeRepository surcharges;

    public PriceTableService(PriceTableRepository tables, PriceRateRepository rates,
                             SurchargeRepository surcharges) {
        this.tables = tables;
        this.rates = rates;
        this.surcharges = surcharges;
    }

    @Transactional(readOnly = true)
    public List<PriceTable> listAll() {
        return tables.findAllByOrderByEffectiveFromDescIdDesc();
    }

    @Transactional(readOnly = true)
    public PriceTable getById(Long id) {
        return tables.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Price table not found: " + id));
    }

    @Transactional
    public PriceTable create(String code, String name, LocalDate from, LocalDate to, Integer divisor) {
        code = code == null ? "" : code.trim().toUpperCase();
        validate(code, name, from, to, divisor);
        if (tables.existsByCodeIgnoreCase(code)) {
            throw new IllegalArgumentException("Code already exists: " + code);
        }
        PriceTable t = new PriceTable();
        t.setCode(code);
        t.setName(name.trim());
        t.setEffectiveFrom(from);
        t.setEffectiveTo(to);
        t.setVolumetricDivisor(divisor);
        t.setStatus(PriceStatus.DRAFT);
        return tables.save(t);
    }

    @Transactional
    public PriceTable update(Long id, String name, LocalDate from, LocalDate to, Integer divisor) {
        PriceTable t = getById(id);
        requireDraft(t);
        validate(t.getCode(), name, from, to, divisor);
        t.setName(name.trim());
        t.setEffectiveFrom(from);
        t.setEffectiveTo(to);
        t.setVolumetricDivisor(divisor);
        return t; // entity đang managed, tự flush
    }

    @Transactional
    public void activate(Long id) {
        PriceTable t = getById(id);
        requireDraft(t);
        if (rates.countByPriceTableId(id) == 0) {
            throw new IllegalArgumentException("Price table has no rates yet");
        }
        // nếu chỉ cho 1 bảng giá ACTIVE tại 1 thời điểm: chuyển bảng cũ sang trạng thái
        // hết hiệu lực
        for (PriceTable old : tables.findByStatus(PriceStatus.ACTIVE)) {
            old.setStatus(PriceStatus.EXPIRED); // DB chỉ cho ACTIVE -> EXPIRED
        }
        t.setStatus(PriceStatus.ACTIVE);
    }

    @Transactional
    public void expire(Long id) {
        PriceTable t = getById(id);
        if (t.getStatus() != PriceStatus.ACTIVE) {
            throw new IllegalArgumentException("Only ACTIVE price tables can be expired");
        }
        t.setStatus(PriceStatus.EXPIRED);
    }

    @Transactional
    public void delete(Long id) {
        PriceTable t = getById(id);
        requireDraft(t);
        rates.deleteByPriceTableId(id);
        surcharges.deleteByPriceTableId(id);
        tables.delete(t);
    }

    @Transactional
    public PriceTable duplicate(Long id) {
        PriceTable source = getById(id);
        String copyCode = nextCopyCode(source.getCode());

        PriceTable copy = new PriceTable();
        copy.setCode(copyCode);
        copy.setName(buildCopyName(source.getName()));
        copy.setEffectiveFrom(source.getEffectiveFrom());
        copy.setEffectiveTo(source.getEffectiveTo());
        copy.setVolumetricDivisor(source.getVolumetricDivisor());
        copy.setStatus(PriceStatus.DRAFT);
        PriceTable saved = tables.save(copy);

        List<PriceRate> sourceRates = rates
                .findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(source.getId());
        if (!sourceRates.isEmpty()) {
            List<PriceRate> clonedRates = new ArrayList<>(sourceRates.size());
            for (PriceRate sr : sourceRates) {
                PriceRate cr = new PriceRate();
                cr.setPriceTable(saved);
                cr.setFromZone(sr.getFromZone());
                cr.setToZone(sr.getToZone());
                cr.setServiceType(sr.getServiceType());
                cr.setWeightFromKg(sr.getWeightFromKg());
                cr.setWeightToKg(sr.getWeightToKg());
                cr.setBasePrice(sr.getBasePrice());
                cr.setExtraPricePerKg(sr.getExtraPricePerKg());
                clonedRates.add(cr);
            }
            rates.saveAll(clonedRates);
        }
        return saved;
    }

    private String nextCopyCode(String baseCode) {
        String prefix = baseCode.length() > 22 ? baseCode.substring(0, 22) : baseCode;
        String candidate = prefix + "-COPY";
        int index = 2;
        while (tables.existsByCodeIgnoreCase(candidate)) {
            String suffix = "-V" + index++;
            String trimmed = baseCode.length() + suffix.length() > 30
                    ? baseCode.substring(0, 30 - suffix.length())
                    : baseCode;
            candidate = trimmed + suffix;
        }
        return candidate;
    }

    private String buildCopyName(String baseName) {
        String suffix = " (Copy)";
        if (baseName.length() + suffix.length() <= 150) {
            return baseName + suffix;
        }
        return baseName.substring(0, 150 - suffix.length()) + suffix;
    }

    public void requireDraft(PriceTable t) {
        if (t.getStatus() != PriceStatus.DRAFT) {
            throw new IllegalArgumentException("Only DRAFT price tables can be edited");
        }
    }

    private void validate(String code, String name, LocalDate from, LocalDate to, Integer divisor) {
        if (code.isBlank() || code.length() > 30)
            throw new IllegalArgumentException("Code is required (max 30 chars)");
        if (name == null || name.isBlank())
            throw new IllegalArgumentException("Name is required");
        if (name.trim().length() > 150)
            throw new IllegalArgumentException("Name is too long (max 150 chars)");
        if (from == null)
            throw new IllegalArgumentException("Effective from is required");
        if (to != null && to.isBefore(from))
            throw new IllegalArgumentException("Effective to must not be before effective from");
        if (divisor == null || divisor <= 0 || divisor > 99_999)
            throw new IllegalArgumentException("Volumetric divisor must be from 1 to 99999");
    }
}
