package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.CodCollectionRepository;
import com.example.logistics.entities.enums.CodStatus;
import com.example.logistics.accountant.dto.MyCodRow;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MyCodService {
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final CodCollectionRepository collections;

    public record Summary(BigDecimal pendingAmount, long pendingCount, BigDecimal handedInAmount) {}

    public Summary summary(Long staffId) {
        return new Summary(collections.sumMyCollected(staffId, List.of(CodStatus.PENDING)),
                collections.countByStaffIdAndStatus(staffId, CodStatus.PENDING),
                collections.sumMyCollected(staffId, List.of(CodStatus.REMITTED, CodStatus.RECONCILED)));
    }

    public Page<MyCodRow> list(Long staffId, LocalDate from, LocalDate to, CodStatus status,
                               String waybill, Pageable page) {
        Instant start = (from == null ? LocalDate.of(1900, 1, 1) : from).atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant end = (to == null ? LocalDate.of(9999, 12, 30) : to).plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        if (!start.isBefore(end)) throw new IllegalArgumentException("From date must be on or before to date.");
        return collections.findMyCod(staffId, start, end, status == null ? "" : status.name(),
                waybill == null ? "" : waybill.trim(), page);
    }

    public Optional<MyCodRow> detail(Long staffId, Long id) {
        return collections.findMyCodDetail(staffId, id);
    }

    public Optional<String> proof(Long staffId, Long id) {
        return collections.findMyProofNames(staffId, id).stream().filter(s -> s != null && !s.isBlank()).findFirst();
    }
}
