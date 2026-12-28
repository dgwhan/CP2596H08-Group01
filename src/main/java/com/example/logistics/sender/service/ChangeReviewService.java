package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.ChangeRequest;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** SND-1, phía người duyệt: mỗi vai trò chỉ thấy và xử lý được loại yêu cầu của mình. */
@Service
@RequiredArgsConstructor
public class ChangeReviewService {
    private final ChangeRequestRepository repository;
    private final ChangeRequestService requests;
    private final BankAccountService bankAccounts;
    private final CustomerRepository customers;
    private final UserAccountRepository users;
    private final DocumentStore documents;
    private final AuditService audit;

    public record Row(ChangeRequest request, Map<String, String> old, Map<String, String> fields) {}

    public List<Row> waiting(String type) {
        return rows(repository.findByEntityTypeAndStatusOrderById(type, ChangeRequestStatus.PENDING));
    }

    public List<Row> recentlyReviewed(String type) {
        return rows(repository.findTop20ByEntityTypeAndStatusNotOrderByReviewedAtDesc(type, ChangeRequestStatus.PENDING));
    }

    /** Giấy tờ đính kèm; yêu cầu thuộc loại khác coi như không có. */
    public ResponseEntity<Resource> document(String type, Long id) {
        return repository.findById(id).filter(r -> r.getEntityType().equals(type))
                .map(r -> requests.read(r).file()).map(documents::open).orElse(ResponseEntity.notFound().build());
    }

    /** Duyệt: thay đổi có hiệu lực ngay và ghi lịch sử. {@code type} do trang của người duyệt quyết định. */
    @Transactional
    public void approve(String reviewerEmail, String type, Long id, String note) {
        ChangeRequest r = pending(type, id);
        Map<String, String> f = requests.read(r).fields();
        Customer c = r.getCustomer();
        if (ChangeRequestService.BANK.equals(type)) bankAccounts.apply(c, f);
        else applyCustomer(c, f);

        UserAccount reviewer = close(r, reviewerEmail, ChangeRequestStatus.APPROVED,
                note == null || note.isBlank() ? null : Forms.required(note, 500, "Note"));
        audit.record(reviewer, "CUSTOMER", c.getId(),
                ChangeRequestService.BANK.equals(type) ? "APPROVE_BANK_ACCOUNT" : "APPROVE_LEGAL_CHANGE", requests.old(r), f);
    }

    @Transactional
    public void reject(String reviewerEmail, String type, Long id, String reason) {
        ChangeRequest r = pending(type, id);
        close(r, reviewerEmail, ChangeRequestStatus.REJECTED, Forms.required(reason, 500, "Reason"));
    }

    private List<Row> rows(List<ChangeRequest> list) {
        return list.stream().map(r -> new Row(r, requests.old(r), requests.read(r).fields())).toList();
    }

    private void applyCustomer(Customer c, Map<String, String> f) {
        String tax = f.get("taxCode");
        if (tax != null && customers.existsByTaxCodeAndIdNot(tax, c.getId())) {
            throw new IllegalStateException("Another customer already uses this tax code.");
        }
        c.setName(f.get("name"));
        if (tax != null) {
            c.setTaxCode(tax);
            c.setRepresentativeName(f.get("representativeName"));
        }
        if (CustomerType.BUSINESS.name().equals(f.get("customerType")))
            c.setCustomerType(CustomerType.BUSINESS);
    }

    private ChangeRequest pending(String type, Long id) {
        ChangeRequest r = repository.lockById(id)
                .filter(x -> x.getEntityType().equals(type))
                .orElseThrow(() -> new IllegalArgumentException("Request not found."));
        if (r.getStatus() != ChangeRequestStatus.PENDING) {
            throw new IllegalStateException("This request has already been reviewed.");
        }
        return r;
    }

    private UserAccount close(ChangeRequest r, String reviewerEmail, ChangeRequestStatus status, String note) {
        UserAccount reviewer = users.findByEmailIgnoreCase(reviewerEmail).orElseThrow();
        r.setStatus(status);
        r.setReviewedBy(reviewer);
        r.setReviewedAt(Instant.now());
        r.setReviewNote(note);
        return reviewer;
    }
}
