package com.example.logistics.order.service;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import com.example.logistics.sender.service.SenderDashboardService.Period;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.sender.dto.SenderDashboard;
import com.example.logistics.sender.service.SenderDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** SND-D: báo cáo Excel theo kỳ, gồm số liệu tổng và danh sách đơn. */
@Service
@RequiredArgsConstructor
public class OrderReportService {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SenderDashboardService dashboards;

    // shortcut: dựng cả file trong bộ nhớ, đổi sang SXSSFWorkbook khi một Sender có hơn vài chục nghìn đơn mỗi năm
    @Transactional(readOnly = true)
    public byte[] export(String email, Period p) {
        SenderDashboard d = dashboards.dashboard(email, p);
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Font font = wb.createFont();
            font.setBold(true);
            CellStyle bold = wb.createCellStyle();
            bold.setFont(font);
            CellStyle money = wb.createCellStyle();
            money.setDataFormat(wb.createDataFormat().getFormat("#,##0"));

            Sheet summary = wb.createSheet("Summary");
            append(summary, money, "From", DAY.format(d.from()));
            append(summary, money, "To", DAY.format(d.to()));
            append(summary, money, "Orders created", d.total());
            append(summary, money, "Waiting for confirmation", d.pending());
            append(summary, money, "In transit", d.inTransit());
            append(summary, money, "Delivered", d.delivered());
            append(summary, money, "Failed or returned", d.failed());
            append(summary, money, "With an open complaint", d.inComplaint());
            append(summary, money, "COD to be paid, as of today (VND)", d.codToBePaid());
            append(summary, money, "COD paid in this period (VND)", d.codPaid());
            summary.setColumnWidth(0, 36 * 256);
            summary.setColumnWidth(1, 18 * 256);

            Sheet sheet = wb.createSheet("Orders");
            Row header = append(sheet, money, "Waybill", "Created", "Pickup date", "Recipient", "Phone", "Deliver to",
                    "Service", "Status", "Billable weight (kg)", "COD (VND)", "Fee (VND)");
            header.forEach(c -> {
                c.setCellStyle(bold);
                sheet.setColumnWidth(c.getColumnIndex(), 20 * 256);
            });
            sheet.createFreezePane(0, 1);
            for (ShipmentOrder o : dashboards.allOrders(email, p)) {
                append(sheet, money, o.getWaybillNo(), DAY.format(o.getCreatedAt().atZone(VN)), DAY.format(o.getPickupDate()),
                        o.getRecipientName(), o.getRecipientPhone(), o.getDeliveryAddressLine() + ", "
                                + o.getDeliveryWard().getName() + ", " + o.getDeliveryWard().getProvince().getName(),
                        o.getServiceType().name(), o.getStatus().getLabel(), o.getChargeableWeightKg().toPlainString(),
                        o.getCodAmount(), o.getTotalFee());
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Row append(Sheet sheet, CellStyle money, Object... values) {
        Row row = sheet.createRow(sheet.getPhysicalNumberOfRows());
        for (int c = 0; c < values.length; c++) {
            if (values[c] instanceof Number n) {
                row.createCell(c).setCellValue(n.doubleValue());
                row.getCell(c).setCellStyle(money);
            } else {
                row.createCell(c).setCellValue((String) values[c]);
            }
        }
        return row;
    }
}
