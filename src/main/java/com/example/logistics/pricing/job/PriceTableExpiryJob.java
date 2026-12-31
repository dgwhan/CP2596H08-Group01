package com.example.logistics.pricing.job;

import com.example.logistics.pricing.service.PriceTableService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

@Slf4j
@Component
@RequiredArgsConstructor
public class PriceTableExpiryJob {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final PriceTableService tables;

    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Ho_Chi_Minh")
    public void expireEndedTables() {
        int count = tables.expireEndedTables(LocalDate.now(BUSINESS_ZONE));
        if (count > 0) log.info("Expired {} price table(s) after their effective end date", count);
    }
}
