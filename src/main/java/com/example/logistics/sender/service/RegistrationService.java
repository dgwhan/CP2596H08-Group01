package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.RoleRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.auth.service.PasswordService;
import com.example.logistics.common.constant.RoleConstant;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.SenderAccount;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.CustomerStatus;
import com.example.logistics.entities.enums.CustomerType;
import com.example.logistics.sender.repository.CustomerRepository;
import com.example.logistics.sender.repository.SenderAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/** SND-1: khách tự đăng ký, mặc định INDIVIDUAL, chưa có hợp đồng. */
@Service
@RequiredArgsConstructor
public class RegistrationService {
    static final Duration TOKEN_TTL = Duration.ofHours(24);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CustomerRepository customers;
    private final SenderAccountRepository senders;
    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final ApplicationEventPublisher events;

    @Transactional
    public void register(String name, String email, String phone, String password, String confirm) {
        String fullName = Forms.required(name, 150, "Full name");
        String mail = Forms.email(email);
        String tel = Forms.phone(phone);
        PasswordService.checkNew(password, confirm);
        if (users.findByEmailIgnoreCase(mail).isPresent()) {
            throw new IllegalArgumentException("This email is already registered. Sign in or reset your password.");
        }

        Customer c = new Customer();
        c.setCode("CUS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        c.setCustomerType(CustomerType.INDIVIDUAL);
        c.setName(fullName);
        c.setEmail(mail);
        c.setPhone(tel);
        c.setStatus(CustomerStatus.PENDING); // ACTIVE sau khi xác thực email
        customers.save(c);

        UserAccount u = new UserAccount();
        u.setRole(roles.findByCode(RoleConstant.Sender).orElseThrow());
        u.setCustomer(c);
        u.setEmail(mail);
        u.setPhone(tel);
        u.setPasswordHash(encoder.encode(password));
        u.setEmailVerifiedAt(null);
        String token = issueToken(u);
        users.save(u);

        SenderAccount s = new SenderAccount();
        s.setCustomer(c);
        s.setCode("SND" + c.getId());
        s.setDisplayName(fullName);
        s.setPhone(tel);
        senders.save(s);

        events.publishEvent(new VerifyEmail(mail, token));
    }

    /** false khi link sai, đã dùng hoặc hết hạn. */
    @Transactional
    public boolean verify(String token) {
        if (token == null || token.isBlank()) return false;
        return users.findByVerifyTokenHash(hash(token))
                .filter(u -> u.getVerifyExpiresAt().isAfter(Instant.now()))
                .map(u -> {
                    u.setEmailVerifiedAt(Instant.now());
                    u.setVerifyTokenHash(null);
                    u.setVerifyExpiresAt(null);
                    if (u.getCustomer().getStatus() == CustomerStatus.PENDING) {
                        u.getCustomer().setStatus(CustomerStatus.ACTIVE);
                    }
                    return true;
                })
                .orElse(false);
    }

    /** Không báo email có tồn tại hay không, tránh dò tài khoản. */
    @Transactional
    public void resend(String email) {
        if (email == null || email.isBlank()) return;
        users.findByEmailIgnoreCase(email.trim())
                .filter(u -> u.getEmailVerifiedAt() == null)
                .ifPresent(u -> events.publishEvent(new VerifyEmail(u.getEmail(), issueToken(u))));
    }

    private static String issueToken(UserAccount u) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        u.setVerifyTokenHash(hash(token)); // chỉ lưu hash, lộ DB cũng không dùng được link
        u.setVerifyExpiresAt(Instant.now().plus(TOKEN_TTL));
        return token;
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
