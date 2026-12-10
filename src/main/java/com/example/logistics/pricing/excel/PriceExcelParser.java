package com.example.logistics.pricing.excel;

import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.pricing.dto.PriceImportRow;
import com.example.logistics.pricing.dto.RowError;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Component
public class PriceExcelParser {

    static final List<String> HEADERS = List.of("from_zone", "to_zone", "service_type",
            "weight_from_kg", "weight_to_kg", "base_price", "extra_price_per_kg");
    static final int MAX_ROWS = 2000;

    private final DataFormatter fmt = new DataFormatter();

    public List<PriceImportRow> parse(InputStream in, Map<String, Long> zoneIdByCode, List<RowError> errors) {
        List<PriceImportRow> out = new ArrayList<>();
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            Row header = sheet.getRow(0);
            for (int c = 0; c < HEADERS.size(); c++) {
                String h = header == null ? "" : text(header.getCell(c)).toLowerCase();
                if (!HEADERS.get(c).equals(h)) {
                    errors.add(new RowError(1, HEADERS.get(c), "BAD_HEADER",
                            "Cột " + (c + 1) + " phải có tiêu đề '" + HEADERS.get(c) + "'"));
                }
            }
            if (!errors.isEmpty()) return out;
            if (sheet.getLastRowNum() > MAX_ROWS) {
                errors.add(new RowError(0, "-", "TOO_MANY_ROWS", "File tối đa " + MAX_ROWS + " dòng"));
                return out;
            }
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row r = sheet.getRow(i);
                if (r == null || isBlank(r)) continue;
                int n = i + 1; // số dòng như hiển thị trong Excel
                int before = errors.size();

                Long from = zone(r, 0, n, zoneIdByCode, errors);
                Long to = zone(r, 1, n, zoneIdByCode, errors);
                ServiceType st = service(r, 2, n, errors);
                BigDecimal wf    = dec(r, 3, n, true,  5, 3, errors);   // numeric(8,3)  -> 5 chữ số nguyên, 3 thập phân
                BigDecimal wt    = dec(r, 4, n, true,  5, 3, errors);
                BigDecimal base  = dec(r, 5, n, true, 16, 2, errors);   // numeric(18,2) -> 16 chữ số nguyên, 2 thập phân
                BigDecimal extra = dec(r, 6, n, false, 16, 2, errors);

                if (wf != null && wf.signum() < 0)
                    errors.add(new RowError(n, "weight_from_kg", "NEGATIVE", "Phải ≥ 0"));
                if (wf != null && wt != null && wf.compareTo(wt) >= 0)
                    errors.add(new RowError(n, "weight_to_kg", "RANGE", "Phải lớn hơn weight_from_kg"));
                if (base != null && base.signum() <= 0)
                    errors.add(new RowError(n, "base_price", "NOT_POSITIVE", "Phải > 0"));
                if (extra != null && extra.signum() < 0)
                    errors.add(new RowError(n, "extra_price_per_kg", "NEGATIVE", "Phải ≥ 0"));

                if (errors.size() == before) out.add(new PriceImportRow(n, from, to, st, wf, wt, base, extra));
            }
        } catch (IOException | RuntimeException e) {
            errors.add(new RowError(0, "-", "BAD_FILE", "Không đọc được file, hãy dùng file .xlsx đúng mẫu"));
        }
        return out;
    }

    private String text(Cell c) { return c == null ? "" : fmt.formatCellValue(c).trim(); }

    private boolean isBlank(Row r) {
        for (int c = 0; c < HEADERS.size(); c++) if (!text(r.getCell(c)).isEmpty()) return false;
        return true;
    }

    private Long zone(Row r, int col, int n, Map<String, Long> map, List<RowError> errs) {
        String code = text(r.getCell(col));
        if (code.isEmpty()) { errs.add(new RowError(n, HEADERS.get(col), "REQUIRED", "Bắt buộc nhập")); return null; }
        Long id = map.get(code.toUpperCase());
        if (id == null) errs.add(new RowError(n, HEADERS.get(col), "ZONE_NOT_FOUND", "Không có vùng '" + code + "'"));
        return id;
    }

    private ServiceType service(Row r, int col, int n, List<RowError> errs) {
        String v = text(r.getCell(col));
        if (v.isEmpty()) { errs.add(new RowError(n, "service_type", "REQUIRED", "Bắt buộc nhập")); return null; }
        try { return ServiceType.valueOf(v.toUpperCase()); }
        catch (IllegalArgumentException e) {
            errs.add(new RowError(n, "service_type", "BAD_ENUM",
                    "'" + v + "' không hợp lệ, chọn: " + Arrays.toString(ServiceType.values())));
            return null;
        }
    }

    private BigDecimal dec(Row r, int col, int n, boolean required,
                           int maxIntDigits, int maxScale, List<RowError> errs) {
        String v = text(r.getCell(col)).replace(",", "");
        if (v.isEmpty()) {
            if (required) errs.add(new RowError(n, HEADERS.get(col), "REQUIRED", "Bắt buộc nhập"));
            return null;
        }
        BigDecimal d;
        try {
            d = new BigDecimal(v);
        } catch (NumberFormatException e) {
            errs.add(new RowError(n, HEADERS.get(col), "NOT_A_NUMBER", "'" + v + "' không phải số"));
            return null;
        }

        BigDecimal s = d.stripTrailingZeros();   // 5.500 → 5.5, 100 → 1E+2
        if (s.scale() > maxScale) {
            errs.add(new RowError(n, HEADERS.get(col), "TOO_MANY_DECIMALS",
                    "Tối đa " + maxScale + " chữ số thập phân"));
            return null;
        }
        if (s.precision() - s.scale() > maxIntDigits) {
            errs.add(new RowError(n, HEADERS.get(col), "TOO_LARGE", "Giá trị quá lớn"));
            return null;
        }
        return d;
    }
}