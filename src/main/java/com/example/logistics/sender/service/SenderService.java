package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.SenderAccount;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.CustomerStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.SenderAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SenderService {
    private final SenderAccountRepository senders;
    private final UserAccountRepository users;
    private final AuditService audit;

    public SenderAccount current(String email) {
        return senders.findByLoginEmail(email)
                .orElseThrow(() -> new IllegalStateException("No sender account for this user."));
    }

    /** Module tạo đơn phải gọi hàm này trước khi lưu đơn. */
    public static boolean canCreateOrder(SenderAccount sender, LocalDate today) {
        Contract c = sender.getContract();
        return sender.isActive()
                && sender.getCustomer().getStatus() == CustomerStatus.ACTIVE
                && c != null && c.getStatus() == ContractStatus.ACTIVE
                && !today.isBefore(c.getStartDate())
                && (c.getEndDate() == null || !today.isAfter(c.getEndDate()));
    }

    /** Chỉ các trường được tự sửa. Email đăng nhập (user_account.email) không đổi. */
    @Transactional
    public void updateContact(String loginEmail, String contactName, String phone, String email) {
        SenderAccount sender = current(loginEmail);
        Customer c = sender.getCustomer();
        Map<String, String> before = contact(c);

        c.setContactName(c.getCustomerType() == CustomerType.BUSINESS
                ? Forms.required(contactName, 150, "Contact person") : null);
        c.setPhone(Forms.phone(phone));
        c.setEmail(Forms.email(email));
        sender.setPhone(c.getPhone());

        audit.record(users.findByEmailIgnoreCase(loginEmail).orElseThrow(),
                "CUSTOMER", c.getId(), "UPDATE_CONTACT", before, contact(c));
    }

    private static Map<String, String> contact(Customer c) {
        return Map.of("contactName", String.valueOf(c.getContactName()),
                "phone", String.valueOf(c.getPhone()),
                "email", String.valueOf(c.getEmail()));
    }
}
