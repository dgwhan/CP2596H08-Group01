package com.example.logistics.sender.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
public class SenderCreatedMailer {
    private final ObjectProvider<JavaMailSender> mail;
    private final boolean logPassword;

    SenderCreatedMailer(ObjectProvider<JavaMailSender> mail,
                        @Value("${app.log-temp-password:false}") boolean logPassword) {
        this.mail = mail;
        this.logPassword = logPassword;
    }

    // mặc định chạy sau khi commit: giao dịch lỗi thì không gửi mail
    // shortcut: gửi lỗi chỉ ghi log, cần nút "gửi lại mật khẩu tạm" trước khi chạy thật
    @TransactionalEventListener
    public void on(SenderCreated e) {
        if (logPassword) log.warn("DEV ONLY - temp password for {}: {}", e.email(), e.tempPassword());
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null) {
            log.warn("Mail is not configured, no email sent to {}", e.email());
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(e.email());
        message.setSubject("Your KARGO sender account");
        message.setText("Sign in with this email and the temporary password: " + e.tempPassword()
                + "\nYou will be asked to change it.");
        try {
            sender.send(message);
        } catch (MailException ex) {
            log.error("Could not email {}", e.email(), ex);
        }
    }
}
