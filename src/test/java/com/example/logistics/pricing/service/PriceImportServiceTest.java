package com.example.logistics.pricing.service;

import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.PricingZone;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.pricing.dto.PriceImportRow;
import com.example.logistics.pricing.dto.RowError;
import com.example.logistics.pricing.excel.PriceExcelParser;
import com.example.logistics.pricing.repository.PricingZoneRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doAnswer;

@ExtendWith(MockitoExtension.class)
class PriceImportServiceTest {
    @Mock
    private PriceTableService tables;
    @Mock
    private PriceRateService rates;
    @Mock
    private PricingZoneRepository zones;
    @Mock
    private PriceExcelParser parser;

    private PriceImportService service;
    private PricingZone from;
    private PricingZone to;
    private MockMultipartFile file;

    @BeforeEach
    void setUp() {
        service = new PriceImportService(tables, rates, zones, parser);
        from = zone(1L, "NORTH");
        to = zone(2L, "SOUTH");
        when(zones.findAllByOrderByCodeAsc()).thenReturn(List.of(from, to));
        when(rates.listByTable(5L)).thenReturn(List.of());
        file = new MockMultipartFile("file", "rates.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                new byte[] { 1, 2, 3 });
    }

    @Test
    void importsValidNonOverlappingRows() {
        List<PriceImportRow> rows = List.of(row(2, "0", "1"), row(3, "1", "2"));
        when(parser.parse(any(InputStream.class), anyMap(), anyList())).thenReturn(rows);

        var result = service.importRates(5L, file);

        assertThat(result.imported()).isEqualTo(2);
        assertThat(result.errors()).isEmpty();
        verify(rates).create(5L, 1L, 2L, ServiceType.STANDARD,
                decimal("0"), decimal("1"), decimal("25000"), decimal("1200"));
        verify(rates).create(5L, 1L, 2L, ServiceType.STANDARD,
                decimal("1"), decimal("2"), decimal("25000"), decimal("1200"));
    }

    @Test
    void parserErrorsPreventAllRowsFromBeingWritten() {
        doAnswer(invocation -> {
            List<RowError> errors = invocation.getArgument(2);
            errors.add(new RowError(2, "base_price", "REQUIRED", "Required"));
            return List.of(row(3, "1", "2"));
        }).when(parser).parse(any(InputStream.class), anyMap(), anyList());

        var result = service.importRates(5L, file);

        assertThat(result.imported()).isZero();
        assertThat(result.errors()).extracting(RowError::code).containsExactly("REQUIRED");
        verify(rates, never()).create(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void emptyFileReturnsAnErrorAndWritesNothing() {
        when(parser.parse(any(InputStream.class), anyMap(), anyList())).thenReturn(List.of());

        var result = service.importRates(5L, file);

        assertThat(result.imported()).isZero();
        assertThat(result.errors()).singleElement().extracting(RowError::code).isEqualTo("EMPTY_FILE");
        verify(rates, never()).create(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void overlapWithExistingRatePreventsPartialImport() {
        PriceRate existing = new PriceRate();
        existing.setFromZone(from);
        existing.setToZone(to);
        existing.setServiceType(ServiceType.STANDARD);
        existing.setWeightFromKg(decimal("0.5"));
        existing.setWeightToKg(decimal("1.5"));
        when(rates.listByTable(5L)).thenReturn(List.of(existing));
        when(parser.parse(any(InputStream.class), anyMap(), anyList())).thenReturn(List.of(row(2, "1", "2")));

        var result = service.importRates(5L, file);

        assertThat(result.imported()).isZero();
        assertThat(result.errors()).singleElement().extracting(RowError::code).isEqualTo("OVERLAP_EXISTING");
        verify(rates, never()).create(any(), any(), any(), any(), any(), any(), any(), any());
    }

    private PriceImportRow row(int rowNumber, String start, String end) {
        return new PriceImportRow(rowNumber, 1L, 2L, ServiceType.STANDARD,
                decimal(start), decimal(end), decimal("25000"), decimal("1200"));
    }

    private PricingZone zone(Long id, String code) {
        PricingZone zone = new PricingZone();
        zone.setId(id);
        zone.setCode(code);
        return zone;
    }

    private BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
