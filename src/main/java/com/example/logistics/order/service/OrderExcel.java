package com.example.logistics.order.service;

import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.entities.enums.PickupSlot;
import com.example.logistics.entities.enums.ServiceType;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** File Excel import đơn: đọc từng dòng thành chữ và tạo file mẫu. Kiểm tra dữ liệu nằm ở {@link OrderImportService}. */
@Component
public class OrderExcel {
    static final int MAX_ROWS = 500;

    /** {@code header} là tiêu đề cột trong file, {@code field} là tên trường của OrderForm. */
    record Column(String header, String field, String rule) {}

    static final List<Column> COLUMNS = List.of(
            new Column("recipient_name", "recipientName", "Required."),
            new Column("recipient_phone", "recipientPhone",
                    "Required. 10-11 digits starting with 0. Keep the cell as text."),
            new Column("delivery_ward_code", "deliveryWardCode", "Required. Copy the code from the Wards sheet."),
            new Column("delivery_address", "deliveryAddressLine", "Required. Street address."),
            new Column("goods_type", "goodsType", "Required. " + names(GoodsType.values())),
            new Column("goods_description", "description", "Optional."),
            new Column("quantity", "quantity", "Required. Number of packages, at most 999."),
            new Column("weight_kg", "weightKg", "Required. Weight of one package."),
            new Column("length_cm", "lengthCm", "Required. Length of one package."),
            new Column("width_cm", "widthCm", "Required. Width of one package."),
            new Column("height_cm", "heightCm", "Required. Height of one package."),
            new Column("declared_value", "declaredValue", "Optional. VND."),
            new Column("fragile", "fragile", "Optional. YES or NO."),
            new Column("service_type", "serviceType", "Required. " + names(ServiceType.values())),
            new Column("pickup_date", "pickupDate", "Required. YYYY-MM-DD."),
            new Column("pickup_slot", "pickupSlot", "Required. " + names(PickupSlot.values())),
            new Column("cod_amount", "codAmount", "Optional. VND. Leave empty when there is no COD."));
    // giữ số 0 đầu và không để Excel tự đổi định dạng ngày
    private static final Set<String> AS_TEXT = Set.of("recipientPhone", "deliveryWardCode", "pickupDate");

    /** {@code number} là số dòng như hiển thị trong Excel; {@code values} theo tên trường, bỏ ô trống. */
    record ExcelRow(int number, Map<String, String> values) {}

    List<ExcelRow> read(InputStream in) {
        List<ExcelRow> rows = new ArrayList<>();
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            Row header = sheet.getRow(0);
            for (int c = 0; c < COLUMNS.size(); c++) {
                String expected = COLUMNS.get(c).header();
                if (header == null || !expected.equalsIgnoreCase(text(header.getCell(c)))) {
                    throw new IllegalArgumentException("Column " + (c + 1) + " must be \"" + expected
                            + "\". Download the template and fill in its first sheet.");
                }
            }
            for (Row row : sheet) {
                if (row.getRowNum() == 0) continue;
                Map<String, String> values = new LinkedHashMap<>();
                for (int c = 0; c < COLUMNS.size(); c++) {
                    String v = text(row.getCell(c));
                    if (!v.isEmpty()) values.put(COLUMNS.get(c).field(), v);
                }
                if (!values.isEmpty()) rows.add(new ExcelRow(row.getRowNum() + 1, values));
                if (rows.size() > MAX_ROWS) {
                    throw new IllegalArgumentException("A file can have at most " + MAX_ROWS + " orders.");
                }
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (IOException | RuntimeException e) { // POI ném nhiều loại lỗi với file hỏng
            throw new IllegalArgumentException("The file could not be read. Use the .xlsx template.", e);
        }
        if (rows.isEmpty()) throw new IllegalArgumentException("The file has no orders.");
        return rows;
    }

    private static String text(Cell cell) {
        if (cell == null) return "";
        // tính lại công thức: giá trị lưu sẵn có thể thiếu và bị đọc thành 0, làm sai tiền COD
        if (cell.getCellType() == CellType.FORMULA) {
            cell.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator().evaluateInCell(cell);
        }
        CellType type = cell.getCellType();
        if (type == CellType.STRING) return cell.getStringCellValue().trim();
        if (type != CellType.NUMERIC) return new DataFormatter().formatCellValue(cell).trim();
        if (DateUtil.isCellDateFormatted(cell)) return cell.getLocalDateTimeCellValue().toLocalDate().toString();
        // lấy giá trị thật, không lấy số đã làm tròn theo định dạng ô
        return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
    }

    byte[] template(List<WardCatalog> wards) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Font font = wb.createFont();
            font.setBold(true);
            CellStyle bold = wb.createCellStyle();
            bold.setFont(font);
            CellStyle asText = wb.createCellStyle();
            asText.setDataFormat(wb.createDataFormat().getFormat("@"));

            Sheet orders = wb.createSheet("Orders"); // sheet đầu: read() chỉ đọc sheet này
            header(orders, bold, COLUMNS.stream().map(Column::header).toArray(String[]::new));
            for (int c = 0; c < COLUMNS.size(); c++) {
                switch (COLUMNS.get(c).field()) {
                    case "goodsType" -> choices(orders, c, GoodsType.values());
                    case "serviceType" -> choices(orders, c, ServiceType.values());
                    case "pickupSlot" -> choices(orders, c, PickupSlot.values());
                    default -> {
                        if (AS_TEXT.contains(COLUMNS.get(c).field())) orders.setDefaultColumnStyle(c, asText);
                    }
                }
            }

            Sheet guide = wb.createSheet("Guide");
            header(guide, bold, "Column", "Rule");
            for (Column c : COLUMNS) append(guide, c.header(), c.rule());
            append(guide, "Note", "The sender and pickup address come from your default pickup address.");
            append(guide, "Note", "At most " + MAX_ROWS + " orders per file. Valid rows are sent to KARGO right away.");

            Sheet list = wb.createSheet("Wards");
            header(list, bold, "Province", "Ward", "delivery_ward_code");
            for (WardCatalog w : wards) append(list, w.getProvince().getName(), w.getName(), w.getCode());

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void header(Sheet sheet, CellStyle bold, String... titles) {
        append(sheet, titles);
        for (int c = 0; c < titles.length; c++) {
            sheet.getRow(0).getCell(c).setCellStyle(bold);
            sheet.setColumnWidth(c, 24 * 256);
        }
        sheet.createFreezePane(0, 1);
    }

    private static void append(Sheet sheet, String... values) {
        Row row = sheet.createRow(sheet.getPhysicalNumberOfRows());
        for (int c = 0; c < values.length; c++) row.createCell(c).setCellValue(values[c]);
    }

    private static void choices(Sheet sheet, int col, Enum<?>[] values) {
        DataValidationHelper helper = sheet.getDataValidationHelper();
        DataValidation dv = helper.createValidation(
                helper.createExplicitListConstraint(Arrays.stream(values).map(Enum::name).toArray(String[]::new)),
                new CellRangeAddressList(1, MAX_ROWS, col, col));
        dv.setShowErrorBox(true);
        dv.setSuppressDropDownArrow(true); // với XSSF, true nghĩa là HIỆN mũi tên
        sheet.addValidationData(dv);
    }

    private static String names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).collect(Collectors.joining(", ", "One of: ", "."));
    }
}
