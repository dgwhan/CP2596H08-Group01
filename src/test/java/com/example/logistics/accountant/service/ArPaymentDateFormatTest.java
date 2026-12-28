package com.example.logistics.accountant.service;

import com.example.logistics.accountant.dto.RecordPaymentRequest;
import org.junit.jupiter.api.Test;
import org.springframework.core.convert.TypeDescriptor;
import org.springframework.format.support.DefaultFormattingConversionService;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArPaymentDateFormatTest {
    @Test
    void bindsVietnamesePaymentDate() throws Exception {
        var conversion = new DefaultFormattingConversionService();
        var target = new TypeDescriptor(RecordPaymentRequest.class.getDeclaredField("paidDate"));
        Object date = conversion.convert("25/12/2026", TypeDescriptor.valueOf(String.class), target);
        assertEquals(LocalDate.of(2026, 12, 25), date);
    }
}
