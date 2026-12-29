package com.example.logistics.accountant.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class PayrollClockConfiguration {
    @Bean
    Clock payrollClock() {
        return Clock.system(ZoneId.of("Asia/Ho_Chi_Minh"));
    }
}
