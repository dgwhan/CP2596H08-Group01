package com.example.logistics.order.service;

import com.example.logistics.common.excel.ExcelSheets;
import com.example.logistics.sender.dto.SenderDashboard;
import com.example.logistics.sender.service.SenderDashboardService;
import com.example.logistics.sender.service.SenderDashboardService.Period;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.List;

/** SND-D: báo cáo Excel theo kỳ, gồm số liệu tổng và danh sách đơn. */
@Service
@RequiredArgsConstructor
public class OrderReportService {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final SenderDashboardService dashboards;

    @Transactional(readOnly = true)
    public byte[] export(String email, Period p) {
        SenderDashboard d = dashboards.dashboard(email, p);
        return new ExcelSheets().summary("Summary", List.of(
                new Object[]{"From", d.from()},
                new Object[]{"To", d.to()},
                new Object[]{"Orders created", d.total()},
                new Object[]{"Waiting for confirmation", d.pending()},
                new Object[]{"In transit", d.inTransit()},
                new Object[]{"Delivered", d.delivered()},
                new Object[]{"Failed or returned", d.failed()},
                new Object[]{"With an open complaint", d.inComplaint()},
                new Object[]{"COD to be paid, as of today (VND)", d.codToBePaid()},
                new Object[]{"COD paid in this period (VND)", d.codPaid()}
        )).table("Orders", List.of("Waybill", "Created", "Pickup date", "Recipient", "Phone", "Deliver to",
                "Service", "Status", "Billable weight (kg)", "COD (VND)", "Fee (VND)"),
                dashboards.allOrders(email, p).stream().map(o -> new Object[]{o.getWaybillNo(),
                        o.getCreatedAt().atZone(VN).toLocalDate(), o.getPickupDate(), o.getRecipientName(),
                        o.getRecipientPhone(), o.getDeliveryAddressLine() + ", " + o.getDeliveryWard().getName() + ", "
                                + o.getDeliveryWard().getProvince().getName(),
                        o.getServiceType().name(), o.getStatus().getLabel(), o.getChargeableWeightKg().toPlainString(),
                        o.getCodAmount(), o.getTotalFee()}).toList()).toBytes();
    }
}
