package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.entities.enums.CustomerType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ChangeRequestService {
    public static final String CUSTOMER = "CUSTOMER";         // Admin duyệt
    public static final String BANK = "BANK_ACCOUNT";         // Accountant duyệt

    private final ChangeRequestRepository requests;
    private final UserAccountRepository users;
    private final SenderService senders;
    private final DocumentStore documents;
    private final JsonMapper json;

    /** Nội dung cột new_value. */
    public record Change(Map<String, String> fields, String file) {}

    public Change read(ChangeRequest r) {
        return json.readValue(r.getNewValue(), Change.class);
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
            fields.put("name", Forms.required(input.get("name"), 150, "Name"));
            old.put("name", c.getName());
            if (c.getCustomerType() == CustomerType.BUSINESS) {
                String tax = Forms.required(input.get("taxCode"), 20, "Tax code");
                if (!tax.matches("\\d{10}(-\\d{3})?")) throw new IllegalArgumentException("Tax code is not valid.");
                fields.put("taxCode", tax);
                fields.put("representativeName",
                        Forms.required(input.get("representativeName"), 150, "Legal representative"));
                old.put("taxCode", c.getTaxCode());
                old.put("representativeName", c.getRepresentativeName());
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
}
