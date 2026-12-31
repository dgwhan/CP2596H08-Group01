package com.example.logistics.accountant.service;

import com.example.logistics.entities.ChangeRequest;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.service.ChangeRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Provides bank account requests for the Accountant review screens. */
@Service
@RequiredArgsConstructor
public class BankVerificationService {
    private final ChangeRequestRepository repository;
    private final ChangeRequestService requests;

    public record Row(Long id, String customer, String customerCode, String bank, String maskedNumber,
                      Map<String, String> current, Map<String, String> requested, ChangeRequestStatus status,
                      String document, Instant submittedAt, Instant reviewedAt, String reviewer, String note) { }

    /** Lists requests matching the selected status and search text. */
    @Transactional(readOnly = true)
    public List<Row> list(ChangeRequestStatus status, String query) {
        String search = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return repository.findByEntityTypeAndStatusOrderById(ChangeRequestService.BANK, status).stream()
                .map(this::row)
                .filter(row -> matches(row, search)).toList();
    }

    /** Loads one bank account request for review or history. */
    @Transactional(readOnly = true)
    public java.util.Optional<Row> detail(Long id) {
        return repository.findById(id).filter(request -> ChangeRequestService.BANK.equals(request.getEntityType()))
                .map(this::row);
    }

    private Row row(ChangeRequest request) {
        var change = requests.read(request);
        var fields = change.fields();
        String number = fields.getOrDefault("accountNumber", "");
        String masked = number.isEmpty() ? "—" : "•••• " + number.substring(Math.max(0, number.length() - 4));
        return new Row(request.getId(), request.getCustomer().getName(), request.getCustomer().getCode(),
                fields.get("bankName"), masked, requests.old(request), fields, request.getStatus(), change.file(),
                request.getCreatedAt(), request.getReviewedAt(),
                request.getReviewedBy() == null ? null : request.getReviewedBy().getEmail(), request.getReviewNote());
    }

    private static boolean matches(Row row, String search) {
        return row.id().toString().contains(search)
                || contains(row.customer(), search) || contains(row.customerCode(), search)
                || contains(row.bank(), search) || contains(row.requested().get("accountNumber"), search);
    }

    private static boolean contains(String value, String search) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(search);
    }
}
