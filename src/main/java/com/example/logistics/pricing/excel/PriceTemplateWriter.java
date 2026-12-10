package com.example.logistics.pricing.excel;

import com.example.logistics.entities.PricingZone;
import com.example.logistics.entities.enums.ServiceType;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;

@Component
public class PriceTemplateWriter {

    // HEADERS và MAX_ROWS lấy từ parser để file mẫu luôn khớp với bộ đọc
    private static final List<String> HEADERS = PriceExcelParser.HEADERS;
    private static final int LAST_ROW = PriceExcelParser.MAX_ROWS;   // dòng cuối (index 0-based) được gắn kiểm tra

    public byte[] write(List<PricingZone> zones) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet rates = wb.createSheet("Rates");   // sheet 0: parser chỉ đọc sheet này
            Sheet guide = wb.createSheet("Guide");

            writeRatesSheet(wb, rates, zones.size());
            writeGuideSheet(wb, guide, zones);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Không tạo được file mẫu", e);
        }
    }

    private void writeRatesSheet(Workbook wb, Sheet sheet, int zoneCount) {
        CellStyle headerStyle = headerStyle(wb);
        Row header = sheet.createRow(0);
        for (int c = 0; c < HEADERS.size(); c++) {
            Cell cell = header.createCell(c);
            cell.setCellValue(HEADERS.get(c));
            cell.setCellStyle(headerStyle);
            sheet.setColumnWidth(c, 20 * 256);
        }
        sheet.createFreezePane(0, 1);

        DataValidationHelper helper = sheet.getDataValidationHelper();

        // from_zone, to_zone: dropdown lấy từ sheet Guide (bỏ qua nếu chưa có vùng nào)
        if (zoneCount > 0) {
            DataValidationConstraint zoneList =
                    helper.createFormulaListConstraint("Guide!$A$2:$A$" + (zoneCount + 1));
            addValidation(sheet, helper, zoneList, 0, 1, "Mã vùng không hợp lệ",
                    "Chọn mã vùng trong danh sách (xem sheet Guide).");
        }

        // service_type
        String[] types = Arrays.stream(ServiceType.values()).map(Enum::name).toArray(String[]::new);
        addValidation(sheet, helper, helper.createExplicitListConstraint(types), 2, 2,
                "Loại dịch vụ không hợp lệ", "Chọn một giá trị trong danh sách.");

        // weight_from_kg, weight_to_kg >= 0 | base_price > 0 | extra_price_per_kg >= 0
        addValidation(sheet, helper,
                helper.createDecimalConstraint(DataValidationConstraint.OperatorType.GREATER_OR_EQUAL, "0", null),
                3, 4, "Cân nặng không hợp lệ", "Nhập số ≥ 0 (tối đa 3 chữ số thập phân).");
        addValidation(sheet, helper,
                helper.createDecimalConstraint(DataValidationConstraint.OperatorType.GREATER_THAN, "0", null),
                5, 5, "Giá không hợp lệ", "Nhập số > 0 (tối đa 2 chữ số thập phân).");
        addValidation(sheet, helper,
                helper.createDecimalConstraint(DataValidationConstraint.OperatorType.GREATER_OR_EQUAL, "0", null),
                6, 6, "Phụ phí không hợp lệ", "Để trống hoặc nhập số ≥ 0.");
    }

    private void addValidation(Sheet sheet, DataValidationHelper helper, DataValidationConstraint constraint,
                               int firstCol, int lastCol, String title, String message) {
        DataValidation dv = helper.createValidation(constraint,
                new CellRangeAddressList(1, LAST_ROW, firstCol, lastCol));
        dv.setShowErrorBox(true);
        dv.setErrorStyle(DataValidation.ErrorStyle.STOP);
        dv.createErrorBox(title, message);
        dv.setSuppressDropDownArrow(true);   // với XSSF, true nghĩa là HIỆN mũi tên dropdown
        sheet.addValidationData(dv);
    }

    private void writeGuideSheet(Workbook wb, Sheet sheet, List<PricingZone> zones) {
        CellStyle headerStyle = headerStyle(wb);

        // Cột A-B: danh sách vùng (sheet Rates tham chiếu A2:A{n+1})
        Row h = sheet.createRow(0);
        String[] titles = {"Zone code", "Zone name", "", "Service type", "", "Column", "Rule"};
        for (int c = 0; c < titles.length; c++) {
            if (titles[c].isEmpty()) continue;
            Cell cell = h.createCell(c);
            cell.setCellValue(titles[c]);
            cell.setCellStyle(headerStyle);
        }

        for (int i = 0; i < zones.size(); i++) {
            Row r = rowAt(sheet, i + 1);
            r.createCell(0).setCellValue(zones.get(i).getCode());
            r.createCell(1).setCellValue(zones.get(i).getName());
        }

        ServiceType[] types = ServiceType.values();
        for (int i = 0; i < types.length; i++) {
            rowAt(sheet, i + 1).createCell(3).setCellValue(types[i].name());
        }

        String[][] rules = {
                {"from_zone", "Bắt buộc. Mã vùng gửi, phải có trong danh sách bên trái."},
                {"to_zone", "Bắt buộc. Mã vùng nhận."},
                {"service_type", "Bắt buộc. Một trong các loại dịch vụ ở cột D."},
                {"weight_from_kg", "Bắt buộc. Số ≥ 0, tối đa 3 chữ số thập phân."},
                {"weight_to_kg", "Bắt buộc. Phải lớn hơn weight_from_kg. Khoảng cân nặng là [from, to): 0–1 và 1–5 không chồng lấn."},
                {"base_price", "Bắt buộc. Số > 0, tối đa 2 chữ số thập phân."},
                {"extra_price_per_kg", "Tùy chọn. Số ≥ 0."},
                {"Lưu ý", "Mỗi tổ hợp from_zone + to_zone + service_type không được có hai khoảng cân nặng chồng lấn nhau."},
                {"Lưu ý", "Không định dạng ô số theo số chữ số thập phân cố định, vì Excel sẽ làm tròn giá trị hiển thị."},
                {"Lưu ý", "Chỉ nhập dữ liệu ở sheet Rates. Tối đa " + PriceExcelParser.MAX_ROWS + " dòng mỗi lần."}
        };
        for (int i = 0; i < rules.length; i++) {
            Row r = rowAt(sheet, i + 1);
            r.createCell(5).setCellValue(rules[i][0]);
            r.createCell(6).setCellValue(rules[i][1]);
        }

        int[] widths = {14, 28, 3, 16, 3, 22, 90};
        for (int c = 0; c < widths.length; c++) sheet.setColumnWidth(c, widths[c] * 256);
    }

    private Row rowAt(Sheet sheet, int index) {
        Row r = sheet.getRow(index);
        return r != null ? r : sheet.createRow(index);
    }

    private CellStyle headerStyle(Workbook wb) {
        Font font = wb.createFont();
        font.setBold(true);
        CellStyle style = wb.createCellStyle();
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }
}