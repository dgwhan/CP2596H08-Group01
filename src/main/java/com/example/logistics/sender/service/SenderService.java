package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.ContractAppendix;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.AppendixStatus;
import com.example.logistics.entities.enums.CustomerStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SenderService {
    private final CustomerRepository customers;
    private final UserAccountRepository users;
    private final AuditService audit;

    public Customer current(String email) {
        return customers.findByLoginEmail(email)
                .orElseThrow(() -> new IllegalStateException("No customer profile for this user."));
    }

    /** Hợp đồng không bắt buộc; chỉ khách bị khóa hoặc chưa xác thực mới không tạo được đơn. */
    public static boolean canCreateOrder(Customer customer) {
        return customer.getStatus() == CustomerStatus.ACTIVE;
    }

    public static boolean inEffect(ContractAppendix a, LocalDate today) {
        return a.getStatus() == AppendixStatus.ACTIVE
                && !today.isBefore(a.getEffectiveFrom())
                && (a.getEffectiveTo() == null || !today.isAfter(a.getEffectiveTo()));
    }

    /** Chỉ các trường được tự sửa. Email đăng nhập (user_account.email) không đổi. */
    @Transactional
    public void updateContact(String loginEmail, String contactName, String phone, String email) {
        Customer c = current(loginEmail);
        Map<String, String> before = contact(c);

        c.setContactName(c.getCustomerType() == CustomerType.BUSINESS
                ? Forms.required(contactName, 150, "Contact person") : null);
        c.setPhone(Forms.phone(phone));
        c.setEmail(Forms.email(email));

        audit.record(users.findByEmailIgnoreCase(loginEmail).orElseThrow(),
                "CUSTOMER", c.getId(), "UPDATE_CONTACT", before, contact(c));
    }

    private static Map<String, String> contact(Customer c) {
        return Map.of("contactName", String.valueOf(c.getContactName()),
                "phone", String.valueOf(c.getPhone()),
                "email", String.valueOf(c.getEmail()));
    }
}
