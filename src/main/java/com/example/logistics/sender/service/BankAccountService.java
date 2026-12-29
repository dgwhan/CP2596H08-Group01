package com.example.logistics.sender.service;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.BankAccount;
import com.example.logistics.entities.Customer;
import com.example.logistics.sender.repository.BankAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Tài khoản nhận tiền COD. Dữ liệu tài chính: chỉ thay đổi qua yêu cầu đã được Accountant duyệt. */
@Service
@RequiredArgsConstructor
public class BankAccountService {
    private final BankAccountRepository bankAccounts;

    static Map<String, String> validate(Map<String, String> input) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("bankName", Forms.required(input.get("bankName"), 100, "Bank name"));
        String number = Forms.required(input.get("accountNumber"), 30, "Account number");
        if (!number.matches("\\d{6,30}")) throw new IllegalArgumentException("Account number must be 6-30 digits.");
        fields.put("accountNumber", number);
        fields.put("accountHolder", Forms.required(input.get("accountHolder"), 150, "Account holder"));
        return fields;
    }

    static Map<String, String> snapshot(BankAccount b) {
        if (b == null) return Map.of();
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("bankName", b.getBankName());
        fields.put("accountNumber", b.getAccountNumber());
        fields.put("accountHolder", b.getAccountHolder());
        return fields;
    }

    /**
     * Tài khoản nhận tiền của kỳ đối soát: tài khoản mới nhất đã có hiệu lực khi kỳ bắt đầu.
     * Lúc đó chưa có tài khoản nào thì lấy tài khoản đầu tiên khách khai báo.
     */
    @Transactional(readOnly = true)
    public Optional<BankAccount> payoutAccount(Long customerId, LocalDate periodFrom) {
        List<BankAccount> oldestFirst = bankAccounts.findByCustomerId(customerId).stream().filter(BankAccount::isActive)
                .sorted(Comparator.comparing(BankAccount::getEffectiveFrom).thenComparing(BankAccount::getId)).toList();
        return oldestFirst.stream().filter(b -> !b.getEffectiveFrom().isAfter(periodFrom)).reduce((older, newer) -> newer)
                .or(() -> oldestFirst.stream().findFirst());
    }

    /** Áp dụng yêu cầu đã duyệt. Tài khoản cũ giữ nguyên để kỳ đang chạy và kỳ đã chốt vẫn trả vào đó. */
    void apply(Customer c, Map<String, String> f) {
        List<BankAccount> all = bankAccounts.findByCustomerId(c.getId());
        BankAccount current = all.stream().filter(BankAccount::isDefault).findFirst().orElse(null);
        all.forEach(a -> a.setDefault(false));
        bankAccounts.flush(); // bỏ cờ cũ trước: unique index chỉ một tài khoản mặc định
        BankAccount b = all.stream()
                .filter(a -> a.getBankName().equalsIgnoreCase(f.get("bankName")) && a.getAccountNumber().equals(f.get("accountNumber")))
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
        c.setBankAccount(b);
    }
}
