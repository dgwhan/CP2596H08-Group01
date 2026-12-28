package com.example.logistics.common.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Gửi email dạng chữ. Lỗi gửi chỉ ghi log, không làm hỏng nghiệp vụ đã lưu. */
@Slf4j
@Component
public class Mailer {
    private final ObjectProvider<JavaMailSender> mail;
    private final String baseUrl;

    Mailer(ObjectProvider<JavaMailSender> mail,
           // lấy từ cấu hình, không từ header Host của request (tránh link giả mạo)
           @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.mail = mail;
        this.baseUrl = baseUrl;
    }

    public String link(String path) {
        return baseUrl + path;
    }

    public void send(String to, String subject, String text) {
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
