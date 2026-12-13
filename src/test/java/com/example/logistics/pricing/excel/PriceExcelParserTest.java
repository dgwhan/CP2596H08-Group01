package com.example.logistics.pricing.excel;

import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.pricing.dto.PriceImportRow;
import com.example.logistics.pricing.dto.RowError;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PriceExcelParserTest {
    private final PriceExcelParser parser = new PriceExcelParser();

    @Test
    void parsesValidRateRowsAndNormalizesEnumValues() throws Exception {
        byte[] workbook = workbook("from_zone", "to_zone", "service_type", "weight_from_kg",
                "weight_to_kg", "base_price", "extra_price_per_kg",
                "north", "south", "standard", "0", "1", "25000", "1200");
        List<RowError> errors = new ArrayList<>();

        List<PriceImportRow> rows = parser.parse(new ByteArrayInputStream(workbook),
                Map.of("NORTH", 1L, "SOUTH", 2L), errors);

        assertThat(errors).isEmpty();
        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.rowNumber()).isEqualTo(2);
            assertThat(row.fromZoneId()).isEqualTo(1L);
            assertThat(row.toZoneId()).isEqualTo(2L);
            assertThat(row.serviceType()).isEqualTo(ServiceType.STANDARD);
            assertThat(row.weightFromKg()).isEqualByComparingTo("0");
            assertThat(row.weightToKg()).isEqualByComparingTo("1");
            assertThat(row.basePrice()).isEqualByComparingTo("25000");
            assertThat(row.extraPricePerKg()).isEqualByComparingTo("1200");
        });
    }

    @Test
    void rejectsIncorrectTemplateHeaders() throws Exception {
        byte[] workbook = workbook("origin_zone", "to_zone", "service_type", "weight_from_kg",
                "weight_to_kg", "base_price", "extra_price_per_kg");
        List<RowError> errors = new ArrayList<>();

        List<PriceImportRow> rows = parser.parse(new ByteArrayInputStream(workbook), Map.of(), errors);

        assertThat(rows).isEmpty();
        assertThat(errors).singleElement().satisfies(error -> {
            assertThat(error.code()).isEqualTo("BAD_HEADER");
            assertThat(error.rowNumber()).isEqualTo(1);
            assertThat(error.column()).isEqualTo("from_zone");
        });
    }

    @Test
    void reportsUnknownZonesEnumsAndInvalidNumericPrecision() throws Exception {
        byte[] workbook = workbook("from_zone", "to_zone", "service_type", "weight_from_kg",
                "weight_to_kg", "base_price", "extra_price_per_kg",
                "UNKNOWN", "SOUTH", "FAST", "0.123456", "1", "25000", "");
        List<RowError> errors = new ArrayList<>();

        List<PriceImportRow> rows = parser.parse(new ByteArrayInputStream(workbook),
                Map.of("SOUTH", 2L), errors);

        assertThat(rows).isEmpty();
        assertThat(errors).extracting(RowError::code)
                .contains("ZONE_NOT_FOUND", "BAD_ENUM", "TOO_MANY_DECIMALS");
    }

    private byte[] workbook(String... cells) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Rates");
            Row header = sheet.createRow(0);
            for (int i = 0; i < PriceExcelParser.HEADERS.size(); i++) {
                header.createCell(i).setCellValue(cells[i]);
            }
            if (cells.length > PriceExcelParser.HEADERS.size()) {
                Row data = sheet.createRow(1);
                for (int i = 0; i < PriceExcelParser.HEADERS.size(); i++) {
                    String value = cells[i + PriceExcelParser.HEADERS.size()];
                    if (value.isEmpty()) continue;
                    try {
                        data.createCell(i).setCellValue(new BigDecimal(value).doubleValue());
                        if (i < 3) data.getCell(i).setCellValue(value);
                    } catch (NumberFormatException e) {
                        data.createCell(i).setCellValue(value);
                    }
                }
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }
}
