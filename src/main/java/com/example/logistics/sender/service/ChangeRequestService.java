package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.ChangeRequestStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.ChangeRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/** SND-1, phía Sender: thông tin pháp lý và tài khoản nhận tiền chỉ đổi được khi có người duyệt. */
@Service
@RequiredArgsConstructor
public class ChangeRequestService {
    public static final String CUSTOMER = "CUSTOMER"; // Admin duyệt: pháp lý và nâng cấp BUSINESS
    public static final String BANK = "BANK_ACCOUNT"; // Accountant duyệt

    private final ChangeRequestRepository requests;
    private final UserAccountRepository users;
    private final SenderService senders;
    private final DocumentStore documents;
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

        if (BANK.equals(type)) {
            fields.putAll(BankAccountService.validate(input));
            old.putAll(BankAccountService.snapshot(c.getBankAccount()));
        } else if (CUSTOMER.equals(type)) {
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

    /**
     * Khóa giải ngân COD: tên pháp nhân, mã số thuế hoặc tài khoản nhận tiền đang chờ duyệt thì chưa biết chắc trả cho ai.
     * ACC-4 phải gọi hàm này trước khi ghi nhận chuyển khoản cho khách.
     */
    @Transactional(readOnly = true)
    public boolean isPayoutOnHold(Long customerId) {
        return requests.existsByCustomerIdAndStatus(customerId, ChangeRequestStatus.PENDING);
    }
}
