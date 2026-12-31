package com.example.logistics.pricing.excel;

import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.pricing.dto.PriceImportRow;
import com.example.logistics.pricing.dto.RowError;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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

    public List<PriceImportRow> parseCsv(InputStream in, Map<String, Long> zoneIdByCode, List<RowError> errors) {
        List<PriceImportRow> out = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            if (line == null) {
                errors.add(new RowError(0, "-", "EMPTY_FILE", "CSV file is empty"));
                return out;
            }
            List<String> header = csvCells(line);
            if (!header.isEmpty()) header.set(0, header.get(0).replace("\uFEFF", ""));
            for (int c = 0; c < HEADERS.size(); c++) {
                String actual = c < header.size() ? header.get(c).trim().toLowerCase() : "";
                if (!HEADERS.get(c).equals(actual)) errors.add(new RowError(1, HEADERS.get(c), "BAD_HEADER",
                        "Column " + (c + 1) + " must be named '" + HEADERS.get(c) + "'"));
            }
            if (!errors.isEmpty()) return out;
            String row;
            int number = 1;
            while ((row = reader.readLine()) != null) {
                number++;
                if (number > MAX_ROWS + 1) {
                    errors.add(new RowError(0, "-", "TOO_MANY_ROWS", "File supports at most " + MAX_ROWS + " rate rows"));
                    return List.of();
                }
                List<String> cells = csvCells(row);
                if (cells.stream().allMatch(String::isBlank)) continue;
                int before = errors.size();
                if (cells.size() != HEADERS.size()) {
                    errors.add(new RowError(number, "-", "BAD_COLUMN_COUNT",
                            "Expected " + HEADERS.size() + " columns, found " + cells.size()));
                    continue;
                }
                Long from = csvZone(cells, 0, number, zoneIdByCode, errors);
                Long to = csvZone(cells, 1, number, zoneIdByCode, errors);
                ServiceType service = csvService(cells, number, errors);
                BigDecimal fromKg = csvDecimal(cells, 3, number, true, 5, 3, errors);
                BigDecimal toKg = csvDecimal(cells, 4, number, true, 5, 3, errors);
                BigDecimal base = csvDecimal(cells, 5, number, true, 12, 2, errors);
                BigDecimal extra = csvDecimal(cells, 6, number, false, 12, 2, errors);
                if (fromKg != null && fromKg.signum() < 0) errors.add(new RowError(number, "weight_from_kg", "NEGATIVE", "Must be >= 0"));
                if (fromKg != null && toKg != null && fromKg.compareTo(toKg) >= 0) errors.add(new RowError(number, "weight_to_kg", "RANGE", "Must be greater than weight_from_kg"));
                if (base != null && base.signum() <= 0) errors.add(new RowError(number, "base_price", "NOT_POSITIVE", "Must be > 0"));
                if (extra != null && extra.signum() < 0) errors.add(new RowError(number, "extra_price_per_kg", "NEGATIVE", "Must be >= 0"));
                if (errors.size() == before) out.add(new PriceImportRow(number, from, to, service, fromKg, toKg, base, extra));
            }
        } catch (IOException | RuntimeException e) {
            errors.add(new RowError(0, "-", "BAD_FILE", "Could not read CSV. Use UTF-8 with the required rate columns."));
        }
        return out;
    }

    private Long csvZone(List<String> cells, int col, int row, Map<String, Long> zoneIdByCode, List<RowError> errors) {
        String value = csvValue(cells, col);
        if (value.isBlank()) { errors.add(new RowError(row, HEADERS.get(col), "REQUIRED", "Required")); return null; }
        Long id = zoneIdByCode.get(value.toUpperCase());
        if (id == null) errors.add(new RowError(row, HEADERS.get(col), "ZONE_NOT_FOUND", "Unknown zone '" + value + "'"));
        return id;
    }

    private ServiceType csvService(List<String> cells, int row, List<RowError> errors) {
        String value = csvValue(cells, 2);
        try { return ServiceType.valueOf(value.trim().toUpperCase()); }
        catch (IllegalArgumentException e) {
            errors.add(new RowError(row, "service_type", "BAD_ENUM", "Choose STANDARD or EXPRESS"));
            return null;
        }
    }

    private BigDecimal csvDecimal(List<String> cells, int col, int row, boolean required,
                                  int maxIntDigits, int maxScale, List<RowError> errors) {
        String value = csvValue(cells, col).replace(",", "").trim();
        if (value.isEmpty()) {
            if (required) errors.add(new RowError(row, HEADERS.get(col), "REQUIRED", "Required"));
            return null;
        }
        try {
            BigDecimal number = new BigDecimal(value);
            BigDecimal normalized = number.stripTrailingZeros();
            if (normalized.scale() > maxScale) {
                errors.add(new RowError(row, HEADERS.get(col), "TOO_MANY_DECIMALS", "At most " + maxScale + " decimal places"));
                return null;
            }
            if (normalized.precision() - normalized.scale() > maxIntDigits) {
                errors.add(new RowError(row, HEADERS.get(col), "TOO_LARGE", "Value is too large"));
                return null;
            }
            return number;
        } catch (NumberFormatException e) {
            errors.add(new RowError(row, HEADERS.get(col), "NOT_A_NUMBER", "Not a number: '" + value + "'"));
            return null;
        }
    }

    private static String csvValue(List<String> cells, int col) {
        return col < cells.size() ? cells.get(col).trim() : "";
    }

    private static List<String> csvCells(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char current = line.charAt(i);
            if (current == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else quoted = !quoted;
            } else if (current == ',' && !quoted) {
                cells.add(cell.toString());
                cell.setLength(0);
            } else cell.append(current);
        }
        if (quoted) throw new IllegalArgumentException("Unclosed quote");
        cells.add(cell.toString());
        return cells;
    }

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
                BigDecimal base  = dec(r, 5, n, true, 12, 2, errors);   // cùng giới hạn với PriceRateService
                BigDecimal extra = dec(r, 6, n, false, 12, 2, errors);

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
