package com.example.logistics.sender.service;

import com.example.logistics.complaint.service.ComplaintResolved;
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
public class SenderMailer {
    private final ObjectProvider<JavaMailSender> mail;
    private final boolean logSecrets;
    private final String baseUrl;

    SenderMailer(ObjectProvider<JavaMailSender> mail,
                 @Value("${app.log-temp-password:false}") boolean logSecrets,
                 // lấy từ cấu hình, không từ header Host của request (tránh link giả mạo)
                 @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.mail = mail;
        this.logSecrets = logSecrets;
        this.baseUrl = baseUrl;
    }

    // mặc định chạy sau khi commit: giao dịch lỗi thì không gửi mail
    // shortcut: gửi lỗi chỉ ghi log, cần nút "gửi lại mật khẩu tạm" trước khi chạy thật
    @TransactionalEventListener
    public void on(SenderCreated e) {
        if (logSecrets) log.warn("DEV ONLY - temp password for {}: {}", e.email(), e.tempPassword());
        send(e.email(), "Your KARGO sender account",
                "Sign in with this email and the temporary password: " + e.tempPassword()
                        + "\nYou will be asked to change it.");
    }

    // gửi lỗi thì khách tự bấm "gửi lại link" ở trang đăng ký
    @TransactionalEventListener
    public void on(VerifyEmail e) {
        String link = baseUrl + "/register/verify?token=" + e.token();
        if (logSecrets) log.warn("DEV ONLY - verification link for {}: {}", e.email(), link);
        send(e.email(), "Verify your KARGO account",
                "Open this link within 24 hours to activate your account:\n" + link);
    }

    /** SND-4: báo kết quả khiếu nại. */
    @TransactionalEventListener
    public void on(ComplaintResolved e) {
        send(e.email(), "Your complaint " + e.complaintNo() + " has been resolved",
                "Result: " + e.result() + "\nDetails: " + baseUrl + "/complaints/" + e.complaintNo());
    }

    private void send(String to, String subject, String text) {
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null) {
            log.warn("Mail is not configured, no email sent to {}", to);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        try {
            sender.send(message);
        } catch (MailException ex) {
            log.error("Could not email {}", to, ex);
        }
    }
}
