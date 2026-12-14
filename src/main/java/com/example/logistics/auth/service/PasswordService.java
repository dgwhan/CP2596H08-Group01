package com.example.logistics.auth.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.entities.UserAccount;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasswordService {
    private final UserAccountRepository users;
    private final PasswordEncoder encoder;

    @Transactional
    public void change(String email, String current, String next, String confirm) {
        UserAccount user = users.findByEmailIgnoreCase(email).orElseThrow();
        if (!encoder.matches(current, user.getPasswordHash())) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        checkNew(next, confirm);
        if (next.equals(current)) throw new IllegalArgumentException("Choose a different password.");
        user.setPasswordHash(encoder.encode(next));
        user.setMustChangePassword(false);
    }

    public static void checkNew(String next, String confirm) {
        // BCrypt chỉ nhận tối đa 72 byte
        if (next == null || next.length() < 8
                || next.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must be 8 to 72 characters.");
        }
        if (!next.equals(confirm)) throw new IllegalArgumentException("Passwords do not match.");
    }
}
