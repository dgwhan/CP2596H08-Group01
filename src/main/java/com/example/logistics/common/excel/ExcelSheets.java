package com.example.logistics.common.excel;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/** File Excel dạng bảng: số có phân cách hàng nghìn, ngày dd/MM/yyyy, ô trống khi null. */
// shortcut: dựng cả file trong bộ nhớ, đổi sang SXSSFWorkbook khi một file có hơn vài chục nghìn dòng
public final class ExcelSheets {
    public static final String CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final XSSFWorkbook wb = new XSSFWorkbook();
    private final CellStyle bold = wb.createCellStyle();
    private final CellStyle money = wb.createCellStyle();

    public ExcelSheets() {
        Font font = wb.createFont();
        font.setBold(true);
        bold.setFont(font);
        money.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
    }

    /** Trang tính có dòng tiêu đề đậm, cố định khi cuộn. */
    public ExcelSheets table(String name, List<String> headers, List<Object[]> rows) {
        Sheet sheet = wb.createSheet(name);
        append(sheet, headers.toArray()).forEach(c -> {
            c.setCellStyle(bold);
            sheet.setColumnWidth(c.getColumnIndex(), 20 * 256);
        });
        sheet.createFreezePane(0, 1);
        rows.forEach(r -> append(sheet, r));
        return this;
    }

    /** Trang tính hai cột: tên và giá trị. */
    public ExcelSheets summary(String name, List<Object[]> rows) {
        Sheet sheet = wb.createSheet(name);
        rows.forEach(r -> append(sheet, r));
        sheet.setColumnWidth(0, 36 * 256);
        sheet.setColumnWidth(1, 18 * 256);
        return this;
    }

    public byte[] toBytes() {
        try (wb; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Row append(Sheet sheet, Object... values) {
        Row row = sheet.createRow(sheet.getPhysicalNumberOfRows());
        for (int c = 0; c < values.length; c++) {
            if (values[c] instanceof Number n) {
                row.createCell(c).setCellValue(n.doubleValue());
                row.getCell(c).setCellStyle(money);
            } else {
                row.createCell(c).setCellValue(values[c] instanceof LocalDate d ? DAY.format(d) : Objects.toString(values[c], ""));
            }
        }
        return row;
    }
}
