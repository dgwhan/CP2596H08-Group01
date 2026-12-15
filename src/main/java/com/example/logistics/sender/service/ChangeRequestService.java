package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.BankAccountRepository;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.sender.repository.CustomerRepository;
import com.example.logistics.sender.repository.SenderAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ChangeRequestService {
    public static final String CUSTOMER = "CUSTOMER";         // Admin duyệt: pháp lý và nâng cấp BUSINESS
    public static final String BANK = "BANK_ACCOUNT";         // Accountant duyệt

    private final ChangeRequestRepository requests;
    private final UserAccountRepository users;
    private final SenderService senders;
    private final SenderAccountRepository senderAccounts;
    private final CustomerRepository customers;
    private final BankAccountRepository bankAccounts;
    private final DocumentStore documents;
    private final AuditService audit;
    private final JsonMapper json;

    /** Nội dung cột new_value. */
    public record Change(Map<String, String> fields, String file) {}

    public Change read(ChangeRequest r) {
        return json.readValue(r.getNewValue(), Change.class);
    }

    public Map<String, String> old(ChangeRequest r) {
        return r.getOldValue() == null ? Map.of() : json.readValue(r.getOldValue(), new TypeReference<>() {});
    }

    @Transactional
    public void submit(String loginEmail, String type, Map<String, String> input, MultipartFile file) {
        SenderAccount sender = senders.current(loginEmail);
        Customer c = sender.getCustomer();
        Map<String, String> fields = new LinkedHashMap<>();
        Map<String, String> old = new LinkedHashMap<>();

        if (BANK.equals(type)) {
            fields.put("bankName", Forms.required(input.get("bankName"), 100, "Bank name"));
            String number = Forms.required(input.get("accountNumber"), 30, "Account number");
            if (!number.matches("\\d{6,30}")) throw new IllegalArgumentException("Account number must be digits.");
            fields.put("accountNumber", number);
            fields.put("accountHolder", Forms.required(input.get("accountHolder"), 150, "Account holder"));
            BankAccount b = sender.getBankAccount();
            if (b != null) {
                old.put("bankName", b.getBankName());
                old.put("accountNumber", b.getAccountNumber());
                old.put("accountHolder", b.getAccountHolder());
            }
        } else if (CUSTOMER.equals(type)) {
            // khách cá nhân gửi kèm upgrade=true là yêu cầu nâng cấp BUSINESS, chung hàng chờ với thay đổi pháp lý
            boolean upgrade = c.getCustomerType() == CustomerType.INDIVIDUAL && "true".equals(input.get("upgrade"));
            fields.put("name", Forms.required(input.get("name"), 150, "Name"));
            old.put("name", c.getName());
            if (c.getCustomerType() == CustomerType.BUSINESS || upgrade) {
                String tax = Forms.required(input.get("taxCode"), 20, "Tax code");
                if (!tax.matches("\\d{10}(-\\d{3})?")) throw new IllegalArgumentException("Tax code is not valid.");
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

    /** Duyệt: thay đổi có hiệu lực ngay và ghi lịch sử. {@code type} lấy từ trang của người duyệt. */
    @Transactional
    public void approve(String reviewerEmail, String type, Long id, String note) {
        ChangeRequest r = pending(type, id);
        Map<String, String> f = read(r).fields();
        Customer c = r.getCustomer();
        SenderAccount sender = senderAccounts.findByCustomerId(c.getId()).orElseThrow();
        if (CUSTOMER.equals(type)) applyCustomer(c, sender, f);
        else applyBank(c, sender, f);

        UserAccount reviewer = close(r, reviewerEmail, ChangeRequestStatus.APPROVED,
                note == null || note.isBlank() ? null : Forms.required(note, 500, "Note"));
        audit.record(reviewer, "CUSTOMER", c.getId(),
                CUSTOMER.equals(type) ? "APPROVE_LEGAL_CHANGE" : "APPROVE_BANK_ACCOUNT", old(r), f);
    }

    @Transactional
    public void reject(String reviewerEmail, String type, Long id, String reason) {
        ChangeRequest r = pending(type, id);
        close(r, reviewerEmail, ChangeRequestStatus.REJECTED, Forms.required(reason, 500, "Reason"));
    }

    private void applyCustomer(Customer c, SenderAccount sender, Map<String, String> f) {
        String tax = f.get("taxCode");
        if (tax != null && customers.existsByTaxCodeAndIdNot(tax, c.getId())) {
            throw new IllegalStateException("Another customer already uses this tax code.");
        }
        // tên hiển thị chỉ đổi theo khi trước đó trùng tên khách (Sender tự đặt tên kho thì giữ)
        if (Objects.equals(sender.getDisplayName(), c.getName())) sender.setDisplayName(f.get("name"));
        c.setName(f.get("name"));
        if (tax != null) {
            c.setTaxCode(tax);
            c.setRepresentativeName(f.get("representativeName"));
        }
        if (CustomerType.BUSINESS.name().equals(f.get("customerType"))) c.setCustomerType(CustomerType.BUSINESS);
    }

    private void applyBank(Customer c, SenderAccount sender, Map<String, String> f) {
        List<BankAccount> all = bankAccounts.findByCustomerId(c.getId());
        BankAccount current = all.stream().filter(BankAccount::isDefault).findFirst().orElse(null);
        all.forEach(a -> a.setDefault(false));
        bankAccounts.flush(); // bỏ cờ cũ trước: unique index chỉ một tài khoản mặc định
        // tài khoản cũ giữ nguyên để kỳ đang chạy và kỳ đã chốt vẫn trả vào đó
        BankAccount b = all.stream()
                .filter(a -> a.getBankName().equalsIgnoreCase(f.get("bankName"))
                        && a.getAccountNumber().equals(f.get("accountNumber")))
                .findFirst()
                .orElseGet(BankAccount::new);
        b.setCustomer(c);
        b.setBankName(f.get("bankName"));
        b.setAccountNumber(f.get("accountNumber"));
        b.setAccountHolder(f.get("accountHolder"));
        b.setDefault(true);
        b.setActive(true);
        // chỉ sửa chủ tài khoản của tài khoản đang dùng thì giữ ngày cũ, nếu không kỳ đang chạy mất tài khoản nhận tiền
        if (b != current) b.setEffectiveFrom(LocalDate.now());
        bankAccounts.save(b);
        sender.setBankAccount(b);
    }

    private ChangeRequest pending(String type, Long id) {
        ChangeRequest r = requests.lockById(id)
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
