package com.example.logistics.sender.service;

import com.example.logistics.common.mail.Mailer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class SenderMailer {
    private final Mailer mailer;
    @Value("${app.log-temp-password:false}")
    private boolean logSecrets;

    // mặc định chạy sau khi commit: giao dịch lỗi thì không gửi mail
    // shortcut: gửi lỗi chỉ ghi log, cần nút "gửi lại mật khẩu tạm" trước khi chạy thật
    @TransactionalEventListener
    public void on(SenderCreated e) {
        if (logSecrets) log.warn("DEV ONLY - temp password for {}: {}", e.email(), e.tempPassword());
        mailer.send(e.email(), "Your KARGO sender account",
                "Sign in with this email and the temporary password: " + e.tempPassword()
                        + "\nYou will be asked to change it.");
    }

    // gửi lỗi thì khách tự bấm "gửi lại link" ở trang đăng ký
    @TransactionalEventListener
    public void on(VerifyEmail e) {
        String link = mailer.link("/register/verify?token=" + e.token());
        if (logSecrets) log.warn("DEV ONLY - verification link for {}: {}", e.email(), link);
        mailer.send(e.email(), "Verify your KARGO account",
                "Open this link within 24 hours to activate your account:\n" + link);
    }
}
