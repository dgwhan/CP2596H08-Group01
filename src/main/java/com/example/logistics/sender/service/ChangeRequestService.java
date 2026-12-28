package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ChangeRequestService {
    public static final String CUSTOMER = "CUSTOMER"; // Admin duyệt: pháp lý và nâng cấp BUSINESS

    private final ChangeRequestRepository requests;
    private final UserAccountRepository users;
    private final SenderService senders;
    private final CustomerRepository customers;
    private final DocumentStore documents;
    private final AuditService audit;
    private final JsonMapper json;

    /** Nội dung cột new_value. */
    public record Change(Map<String, String> fields, String file) {
    }

    public Change read(ChangeRequest r) {
        return json.readValue(r.getNewValue(), Change.class);
    }

    public Map<String, String> old(ChangeRequest r) {
        return r.getOldValue() == null ? Map.of() : json.readValue(r.getOldValue(), new TypeReference<>() {
        });
    }

    @Transactional
    public void submit(String loginEmail, String type, Map<String, String> input, MultipartFile file) {
        Customer c = senders.current(loginEmail);
        Map<String, String> fields = new LinkedHashMap<>();
        Map<String, String> old = new LinkedHashMap<>();

        if (CUSTOMER.equals(type)) {
            // khách cá nhân gửi kèm upgrade=true là yêu cầu nâng cấp BUSINESS, chung hàng
            // chờ với thay đổi pháp lý
            boolean upgrade = c.getCustomerType() == CustomerType.INDIVIDUAL && "true".equals(input.get("upgrade"));
            fields.put("name", Forms.required(input.get("name"), 150, "Name"));
            old.put("name", c.getName());
            if (c.getCustomerType() == CustomerType.BUSINESS || upgrade) {
                String tax = Forms.required(input.get("taxCode"), 20, "Tax code");
                if (!tax.matches("\\d{10}(-\\d{3})?"))
                    throw new IllegalArgumentException("Tax code is not valid.");
                fields.put("taxCode", tax);
                fields.put("representativeName",
                        Forms.required(input.get("representativeName"), 150, "Legal representative"));
                old.put("taxCode", c.getTaxCode());
                old.put("representativeName", c.getRepresentativeName());
            }
            if (upgrade) {
                fields.put("customerType", CustomerType.BUSINESS.name());
                old.put("customerType", CustomerType.INDIVIDUAL.name());
            }
        } else {
            throw new IllegalArgumentException("Unknown request type.");
        }
        if (requests.existsByCustomerIdAndEntityTypeAndStatus(c.getId(), type, ChangeRequestStatus.PENDING)) {
            throw new IllegalStateException("You already have a pending request of this type.");
        }

        ChangeRequest r = new ChangeRequest();
        r.setCustomer(c);
        r.setEntityType(type);
        r.setEntityId(c.getId());
        r.setOldValue(json.writeValueAsString(old));
        r.setNewValue(json.writeValueAsString(new Change(fields, documents.save(file))));
        r.setRequestedBy(users.findByEmailIgnoreCase(loginEmail).orElseThrow());
        requests.save(r);
    }

    /** Duyệt: thay đổi có hiệu lực ngay và ghi lịch sử. */
    @Transactional
    public void approve(String reviewerEmail, Long id, String note) {
        ChangeRequest r = pending(id);
        Map<String, String> f = read(r).fields();
        Customer c = r.getCustomer();
        applyCustomer(c, f);

        UserAccount reviewer = close(r, reviewerEmail, ChangeRequestStatus.APPROVED,
                note == null || note.isBlank() ? null : Forms.required(note, 500, "Note"));
        audit.record(reviewer, "CUSTOMER", c.getId(),
                "APPROVE_LEGAL_CHANGE", old(r), f);
    }

    @Transactional
    public void reject(String reviewerEmail, Long id, String reason) {
        ChangeRequest r = pending(id);
        close(r, reviewerEmail, ChangeRequestStatus.REJECTED, Forms.required(reason, 500, "Reason"));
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

    private ChangeRequest pending(Long id) {
        ChangeRequest r = requests.lockById(id)
                .filter(x -> x.getEntityType().equals(CUSTOMER))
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
