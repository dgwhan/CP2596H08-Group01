package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.CodCollectionRepository;
import com.example.logistics.entities.enums.CodStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class MyCodServiceTest {
    private final CodCollectionRepository collections = mock(CodCollectionRepository.class);
    private final MyCodService service = new MyCodService(collections);

    @Test
    void summaryUsesActualCollectionsForTheStaffAcrossTrips() {
        when(collections.sumMyCollected(7L, List.of(CodStatus.PENDING))).thenReturn(new BigDecimal("1250000"));
        when(collections.countByStaffIdAndStatus(7L, CodStatus.PENDING)).thenReturn(5L);
        when(collections.sumMyCollected(7L, List.of(CodStatus.REMITTED, CodStatus.RECONCILED)))
                .thenReturn(new BigDecimal("400000"));
        var summary = service.summary(7L);
        assertThat(summary.pendingAmount()).isEqualByComparingTo("1250000");
        assertThat(summary.pendingCount()).isEqualTo(5);
        assertThat(summary.handedInAmount()).isEqualByComparingTo("400000");
    }

    @Test
    void dateRangeIncludesTheWholeLastBusinessDay() {
        LocalDate day = LocalDate.of(2027, 1, 1);
        service.list(7L, day, day, CodStatus.PENDING, " KG123 ", PageRequest.of(0, 20));
        verify(collections).findMyCod(7L, day.atStartOfDay(MyCodService.BUSINESS_ZONE).toInstant(),
                day.plusDays(1).atStartOfDay(MyCodService.BUSINESS_ZONE).toInstant(), "PENDING", "KG123", PageRequest.of(0, 20));
    }

    @Test
    void rejectsReversedDateRange() {
        assertThatThrownBy(() -> service.list(7L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 1, 1),
                null, "", PageRequest.of(0, 20))).isInstanceOf(IllegalArgumentException.class);
    }
}
