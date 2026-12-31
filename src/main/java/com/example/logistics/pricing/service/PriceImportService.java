package com.example.logistics.pricing.service;

import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.PricingZone;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.pricing.dto.PriceImportResult;
import com.example.logistics.pricing.dto.PriceImportRow;
import com.example.logistics.pricing.dto.RowError;
import com.example.logistics.pricing.excel.PriceExcelParser;
import com.example.logistics.pricing.repository.PricingZoneRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PriceImportService {
    private final PriceTableService tables;
    private final PriceRateService rates;
    private final PricingZoneRepository zones;
    private final PriceExcelParser parser;

    public PriceImportService(PriceTableService tables, PriceRateService rates, PricingZoneRepository zones, PriceExcelParser parser) {
        this.tables = tables;
        this.rates = rates;
        this.zones = zones;
        this.parser = parser;
    }

    @Transactional
    public PriceImportResult importRates(Long tableId, MultipartFile file) {
        PriceTable table = tables.getById(tableId);
        tables.requireDraft(table);

        Map<String, Long> zoneIdByCode = zones.findAllByOrderByCodeAsc().stream()
                .collect(Collectors.toMap(z -> z.getCode().toUpperCase(), PricingZone::getId));

        List<RowError> errors = new ArrayList<>();
        List<PriceImportRow> rows;
        try (InputStream in = file.getInputStream()) {
            String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
            rows = filename.endsWith(".csv")
                    ? parser.parseCsv(in, zoneIdByCode, errors)
                    : parser.parse(in, zoneIdByCode, errors);
        } catch (IOException e) {
            throw new IllegalArgumentException("Không đọc được file upload");
        }

        if (errors.isEmpty() && rows.isEmpty()) {
            errors.add(new RowError(0, "-", "EMPTY_FILE", "File không có dòng dữ liệu nào"));
        }
        checkOverlap(rows, rates.listByTable(tableId), errors);
        errors.sort(Comparator.comparingInt(RowError::rowNumber));
        if (!errors.isEmpty()) return new PriceImportResult(0, errors);   // không ghi gì

        for (PriceImportRow r : rows) {
            rates.create(tableId, r.fromZoneId(), r.toZoneId(), r.serviceType(),
                    r.weightFromKg(), r.weightToKg(), r.basePrice(), r.extraPricePerKg());
        }
        return new PriceImportResult(rows.size(), List.of());
    }

    private void checkOverlap(List<PriceImportRow> rows, List<PriceRate> existingRates, List<RowError> errors) {
        record Key(Long fromZoneId, Long toZoneId, ServiceType serviceType) {}

        Map<Key, List<PriceImportRow>> fileGroups = rows.stream().collect(
                Collectors.groupingBy(r -> new Key(r.fromZoneId(), r.toZoneId(), r.serviceType()),
                        LinkedHashMap::new, Collectors.toList()));

        Map<Key, List<PriceRate>> dbGroups = existingRates.stream().collect(
                Collectors.groupingBy(r -> new Key(r.getFromZone().getId(), r.getToZone().getId(), r.getServiceType())));

        for (Map.Entry<Key, List<PriceImportRow>> entry : fileGroups.entrySet()) {
            List<PriceImportRow> group = entry.getValue();          // đã theo thứ tự dòng tăng dần
            List<PriceRate> db = dbGroups.getOrDefault(entry.getKey(), List.of());

            for (int j = 0; j < group.size(); j++) {
                PriceImportRow cur = group.get(j);

                // (a) chồng lấn với dòng phía trên trong cùng file: báo ở dòng sau
                PriceImportRow clash = null;
                for (int i = 0; i < j && clash == null; i++) {
                    PriceImportRow prev = group.get(i);
                    if (PriceRateService.overlaps(cur.weightFromKg(), cur.weightToKg(),
                            prev.weightFromKg(), prev.weightToKg())) {
                        clash = prev;
                    }
                }
                if (clash != null) {
                    errors.add(new RowError(cur.rowNumber(), "weight_from_kg", "OVERLAP_IN_FILE",
                            "Khoảng cân nặng chồng lấn với dòng " + clash.rowNumber() + " trong file"));
                    continue;
                }

                // (b) chồng lấn với rate đang có trong bảng giá (DB)
                for (PriceRate ex : db) {
                    if (PriceRateService.overlaps(cur.weightFromKg(), cur.weightToKg(),
                            ex.getWeightFromKg(), ex.getWeightToKg())) {
                        errors.add(new RowError(cur.rowNumber(), "weight_from_kg", "OVERLAP_EXISTING",
                                "Chồng lấn với rate đã có (" + plain(ex.getWeightFromKg()) + "–"
                                        + plain(ex.getWeightToKg()) + " kg)"));
                        break;
                    }
                }
            }
        }
    }

    private static String plain(BigDecimal v) { return v.stripTrailingZeros().toPlainString(); }
}
