package com.yomii_app.backend.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

// Gửi mã OTP qua email. Chưa cấu hình máy chủ mail (spring.mail.host) thì in mã ra log để thử lúc dev.
@Component
public class PasswordResetMailer {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);

    private final ObjectProvider<JavaMailSender> sender;
    private final String from;

    public PasswordResetMailer(ObjectProvider<JavaMailSender> sender,
                               @Value("${app.mail.from:no-reply@yomii.local}") String from) {
        this.sender = sender;
        this.from = from;
    }

    public void sendCode(String email, String username, String code, long minutes) {
        JavaMailSender mail = sender.getIfAvailable();
        if (mail == null) {
            log.warn("Chưa cấu hình gửi mail. Mã đặt lại mật khẩu của {} là {}", username, code);
            return;
        }
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Yomii - Mã đặt lại mật khẩu: " + code);
        message.setText("""
                Xin chào %s,

                Mã xác nhận để đặt lại mật khẩu Yomii của bạn là: %s

                Mã có hiệu lực trong %d phút. Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này.

                Yomii
                """.formatted(username, code, minutes));
        mail.send(message);
    }
}
