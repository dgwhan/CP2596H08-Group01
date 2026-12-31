package com.example.logistics.pricing.service;

import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.Surcharge;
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

    public record PublishCheck(String check, String result, boolean passed) {}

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

    @Transactional(readOnly = true)
    public long contractReferenceCount(Long id) {
        return tables.countContractReferences(id);
    }

    @Transactional(readOnly = true)
    public List<String> contractReferences(Long id) {
        return tables.findContractReferences(id);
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
        List<PublishCheck> checks = publishChecks(t);
        List<String> errors = checks.stream().filter(check -> !check.passed()).map(PublishCheck::result).toList();
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Cannot activate price table: " + String.join("; ", errors));
        }
        // Published tables keep their status until their own end date or manual expiry.
        t.setStatus(PriceStatus.ACTIVE);
    }

    @Transactional(readOnly = true)
    public List<PublishCheck> publishChecks(Long id) {
        return publishChecks(getById(id));
    }

    private List<PublishCheck> publishChecks(PriceTable table) {
        List<PriceRate> tableRates = rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(table.getId());
        boolean datesValid = table.getEffectiveFrom() != null
                && (table.getEffectiveTo() == null || !table.getEffectiveTo().isBefore(table.getEffectiveFrom()))
                && (table.getEffectiveTo() == null || !table.getEffectiveTo().isBefore(LocalDate.now()));
        List<PublishCheck> checks = new ArrayList<>();
        checks.add(new PublishCheck("Table details and effective period", datesValid ? "Passed" : "Effective dates are invalid", datesValid));
        boolean ratesExist = !tableRates.isEmpty();
        checks.add(new PublishCheck("At least one shipping rate", ratesExist ? tableRates.size() + " rate(s) configured" : "Add at least one rate", ratesExist));
        List<String> invalidRates = tableRates.stream()
                .filter(rate -> rate.getBasePrice() == null || rate.getBasePrice().signum() <= 0
                        || rate.getWeightFromKg() == null || rate.getWeightToKg() == null
                        || rate.getWeightFromKg().signum() < 0 || rate.getWeightToKg().compareTo(rate.getWeightFromKg()) <= 0
                        || (rate.getExtraPricePerKg() != null && rate.getExtraPricePerKg().signum() < 0))
                .map(rate -> "rate #" + rate.getId()).toList();
        checks.add(new PublishCheck("Positive prices and valid weight bands",
                invalidRates.isEmpty() ? "Passed" : "Invalid " + String.join(", ", invalidRates), invalidRates.isEmpty()));
        boolean overlap = false;
        for (int i = 0; i < tableRates.size() && !overlap; i++) {
            PriceRate a = tableRates.get(i);
            for (int j = i + 1; j < tableRates.size(); j++) {
                PriceRate b = tableRates.get(j);
                if (a.getFromZone().getId().equals(b.getFromZone().getId())
                        && a.getToZone().getId().equals(b.getToZone().getId())
                        && a.getServiceType() == b.getServiceType()
                        && PriceRateService.overlaps(a.getWeightFromKg(), a.getWeightToKg(), b.getWeightFromKg(), b.getWeightToKg())) {
                    overlap = true;
                    break;
                }
            }
        }
        checks.add(new PublishCheck("Weight bands do not overlap", overlap ? "Overlapping weight bands found" : "Passed", !overlap));
        return checks;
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
    public int expireEndedTables(LocalDate day) {
        List<PriceTable> ended = tables.findByStatusAndEffectiveToLessThan(PriceStatus.ACTIVE, day);
        ended.forEach(table -> table.setStatus(PriceStatus.EXPIRED));
        return ended.size();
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
        List<Surcharge> sourceSurcharges = surcharges.findByPriceTableIdOrderByCodeAsc(source.getId());
        if (!sourceSurcharges.isEmpty()) {
            List<Surcharge> clonedSurcharges = sourceSurcharges.stream().map(sourceSurcharge -> {
                Surcharge copySurcharge = new Surcharge();
                copySurcharge.setPriceTable(saved);
                copySurcharge.setCode(sourceSurcharge.getCode());
                copySurcharge.setName(sourceSurcharge.getName());
                copySurcharge.setCalcType(sourceSurcharge.getCalcType());
                copySurcharge.setValue(sourceSurcharge.getValue());
                copySurcharge.setConditionType(sourceSurcharge.getConditionType());
                copySurcharge.setActive(sourceSurcharge.isActive());
                return copySurcharge;
            }).toList();
            surcharges.saveAll(clonedSurcharges);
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
