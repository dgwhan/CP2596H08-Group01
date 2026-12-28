package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.BankAccount;
import com.example.logistics.entities.Contract;
import com.example.logistics.entities.ContractAppendix;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.enums.AppendixStatus;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.entities.enums.CustomerStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.entities.enums.PriceStatus;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.sender.repository.BankAccountRepository;
import com.example.logistics.sender.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SenderService {
    private final CustomerRepository customers;
    private final UserAccountRepository users;
    private final AuditService audit;
    private final PriceTableRepository priceTables;
    private final BankAccountRepository bankAccounts;

    public Customer current(String email) {
        return customers.findByLoginEmail(email)
                .orElseThrow(() -> new IllegalStateException("No customer profile for this user."));
    }

    /**
     * Module tạo đơn phải gọi hàm này và {@link #priceTable} trước khi lưu đơn.
     * Hợp đồng không bắt buộc; chỉ khách bị khóa hoặc chưa xác thực mới không tạo được đơn.
     */
    public static boolean canCreateOrder(Customer customer) {
        return customer.getStatus() == CustomerStatus.ACTIVE;
    }

    /** Hợp đồng ACTIVE và hôm nay nằm trong thời hạn. Hết hạn thì quay về bảng giá công khai, mất trả sau. */
    public static boolean hasRunningContract(Customer customer, LocalDate today) {
        Contract c = customer.getContract();
        return c != null && c.getStatus() == ContractStatus.ACTIVE
                && !today.isBefore(c.getStartDate())
                && (c.getEndDate() == null || !today.isAfter(c.getEndDate()));
    }

    public static boolean inEffect(ContractAppendix a, LocalDate today) {
        return a.getStatus() == AppendixStatus.ACTIVE
                && !today.isBefore(a.getEffectiveFrom())
                && (a.getEffectiveTo() == null || !today.isAfter(a.getEffectiveTo()));
    }

    /**
     * Bảng giá của Accountant sẽ dùng để tính phí: hợp đồng đang chạy thì chỉ lấy bảng của hợp đồng, không thì bảng công khai.
     * Rỗng: bảng chưa có hoặc hết hiệu lực, PricingService cũng từ chối nên chưa gửi đơn được.
     */
    public Optional<PriceTable> priceTable(Customer customer, LocalDate today) {
        if (hasRunningContract(customer, today)) {
            return Optional.ofNullable(customer.getContract().getPriceTable())
                    .filter(t -> t.getStatus() == PriceStatus.ACTIVE && !today.isBefore(t.getEffectiveFrom())
                            && (t.getEffectiveTo() == null || !today.isAfter(t.getEffectiveTo())));
        }
        return priceTables.findPublic(PriceStatus.ACTIVE, today);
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

    /** Tài khoản nhận COD, không qua duyệt. Tài khoản cũ giữ nguyên để kỳ đang chạy và kỳ đã chốt vẫn trả vào đó. */
    @Transactional
    public void updateBankAccount(String loginEmail, String bankName, String accountNumber, String accountHolder) {
        String bank = Forms.required(bankName, 100, "Bank name");
        String number = Forms.required(accountNumber, 30, "Account number");
        if (!number.matches("\\d{6,30}")) throw new IllegalArgumentException("Account number must be 6-30 digits.");
        String holder = Forms.required(accountHolder, 150, "Account holder");
        Customer c = current(loginEmail);
        Map<String, String> before = c.getBankAccount() == null ? null : bank(c.getBankAccount());

        List<BankAccount> all = bankAccounts.findByCustomerId(c.getId());
        BankAccount current = all.stream().filter(BankAccount::isDefault).findFirst().orElse(null);
        all.forEach(a -> a.setDefault(false));
        bankAccounts.flush(); // bỏ cờ cũ trước: unique index chỉ một tài khoản mặc định
        BankAccount b = all.stream()
                .filter(a -> a.getBankName().equalsIgnoreCase(bank) && a.getAccountNumber().equals(number))
                .findFirst()
                .orElseGet(BankAccount::new);
        b.setCustomer(c);
        b.setBankName(bank);
        b.setAccountNumber(number);
        b.setAccountHolder(holder);
        b.setDefault(true);
        b.setActive(true);
        // chỉ sửa chủ tài khoản của tài khoản đang dùng thì giữ ngày cũ, nếu không kỳ đang chạy mất tài khoản nhận tiền
        if (b != current) b.setEffectiveFrom(LocalDate.now());
        bankAccounts.save(b);
        c.setBankAccount(b);

        audit.record(users.findByEmailIgnoreCase(loginEmail).orElseThrow(),
                "CUSTOMER", c.getId(), "UPDATE_BANK_ACCOUNT", before, bank(b));
    }

    private static Map<String, String> bank(BankAccount b) {
        return Map.of("bankName", b.getBankName(),
                "accountNumber", b.getAccountNumber(),
                "accountHolder", b.getAccountHolder());
    }

    private static Map<String, String> contact(Customer c) {
        return Map.of("contactName", String.valueOf(c.getContactName()),
                "phone", String.valueOf(c.getPhone()),
                "email", String.valueOf(c.getEmail()));
    }
}
