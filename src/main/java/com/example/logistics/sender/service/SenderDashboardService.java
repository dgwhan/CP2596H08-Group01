package com.example.logistics.sender.service;

import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.ComplaintStatus;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.StatementLineType;
import com.example.logistics.entities.enums.StatementStatus;
import com.example.logistics.sender.dto.SenderDashboard;
import com.example.logistics.sender.repository.SenderDashboardRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** SND-D: số liệu của chính Sender đang đăng nhập. */
@Service
@RequiredArgsConstructor
public class SenderDashboardService {
    private static final int MAX_DAYS = 366; // giới hạn kích thước biểu đồ và file Excel
    private static final int DAILY_UP_TO = 62; // kỳ dài hơn thì gộp theo tháng
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final Set<OrderStatus> IN_TRANSIT =
            Set.of(OrderStatus.PICKED_UP, OrderStatus.IN_TRANSIT, OrderStatus.OUT_FOR_DELIVERY);
    private static final Set<OrderStatus> FAILED =
            Set.of(OrderStatus.DELIVERY_FAILED, OrderStatus.RETURNING, OrderStatus.RETURNED);

    private final SenderDashboardRepository repo;
    private final SenderService senders;

    /** Kỳ xem, tính cả hai đầu. */
    public record Period(LocalDate from, LocalDate to) {
        /** Để trống là 30 ngày gần nhất. */
        public static Period of(LocalDate from, LocalDate to) {
            LocalDate end = to == null ? LocalDate.now(VN) : to;
            LocalDate start = from == null ? end.minusDays(29) : from;
            if (start.isAfter(end)) throw new IllegalArgumentException("The start date must be before the end date.");
            if (ChronoUnit.DAYS.between(start, end) >= MAX_DAYS) {
                throw new IllegalArgumentException("Choose a period of at most one year.");
            }
            return new Period(start, end);
        }

        Instant start() {
            return from.atStartOfDay(VN).toInstant();
        }

        Instant end() {
            return to.plusDays(1).atStartOfDay(VN).toInstant();
        }
    }

    @Transactional(readOnly = true)
    public SenderDashboard dashboard(String email, Period p) {
        Long id = senders.current(email).getId();
        List<SenderDashboardRepository.DayCount> rows = repo.countByDayAndStatus(id, p.start(), p.end());
        return new SenderDashboard(p.from(), p.to(),
                rows.stream().mapToLong(SenderDashboardRepository.DayCount::getTotal).sum(),
                sum(rows, Set.of(OrderStatus.PENDING)), sum(rows, IN_TRANSIT),
                sum(rows, Set.of(OrderStatus.DELIVERED)), sum(rows, FAILED),
                repo.countInComplaint(id, ComplaintStatus.OPEN, p.start(), p.end()),
                repo.codToBePaid(id, OrderStatus.DELIVERED, StatementLineType.COD, StatementStatus.PAID),
                repo.codPaid(id, StatementLineType.COD, StatementStatus.PAID, p.start(), p.end()), points(rows, p));
    }

    @Transactional(readOnly = true)
    public Page<ShipmentOrder> orders(String email, Period p, int page) {
        return repo.orders(senders.current(email).getId(), p.start(), p.end(), PageRequest.of(Math.max(page, 0), 20));
    }

    // shortcut: dựng cả file trong bộ nhớ, đổi sang SXSSFWorkbook khi một Sender có hơn vài chục nghìn đơn mỗi năm
    @Transactional(readOnly = true)
    public byte[] export(String email, Period p) {
        SenderDashboard d = dashboard(email, p);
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
            for (ShipmentOrder o : repo.orders(senders.current(email).getId(), p.start(), p.end(), Pageable.unpaged())) {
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

    private static long sum(List<SenderDashboardRepository.DayCount> rows, Set<OrderStatus> statuses) {
        return rows.stream().filter(r -> statuses.contains(OrderStatus.valueOf(r.getStatus())))
                .mapToLong(SenderDashboardRepository.DayCount::getTotal).sum();
    }

    /** Đủ mọi ngày hoặc tháng trong kỳ, kể cả lúc không có đơn. */
    static List<SenderDashboard.Point> points(List<SenderDashboardRepository.DayCount> rows, Period p) {
        boolean daily = ChronoUnit.DAYS.between(p.from(), p.to()) < DAILY_UP_TO;
        DateTimeFormatter label = daily ? DAY : MONTH;
        Map<String, Long> counts = rows.stream().collect(Collectors.groupingBy(r -> label.format(r.getDay()),
                Collectors.summingLong(SenderDashboardRepository.DayCount::getTotal)));
        List<SenderDashboard.Point> points = new ArrayList<>();
        LocalDate at = daily ? p.from() : YearMonth.from(p.from()).atDay(1);
        for (; !at.isAfter(p.to()); at = daily ? at.plusDays(1) : at.plusMonths(1)) {
            points.add(new SenderDashboard.Point(label.format(at), counts.getOrDefault(label.format(at), 0L)));
        }
        return points;
    }
}
