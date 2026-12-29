package com.yomii_app.backend.service;

import com.yomii_app.backend.entity.EmailVerifyCode;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;

// Xác minh email khi đăng ký: gửi mã 6 số, nhập đúng thì tài khoản được nhận xu, đăng truyện.
// Chỉ bắt buộc khi đã cấu hình gửi email (Brevo); chạy local không có mail thì không chặn ai.
@Service
public class EmailVerifyService {
    public static final int VALID_MINUTES = 30;
    public static final int RESEND_SECONDS = 60;
    public static final int MAX_ATTEMPTS = 5;
    public static final String NEED_VERIFY = "Bạn cần xác minh email trước. Vào Cài đặt › Xác minh email để nhận mã.";
    private static final Logger log = LoggerFactory.getLogger(EmailVerifyService.class);

    private final EntityManager entities;
    private final PasswordEncoder passwords;
    private final ObjectProvider<ResetCodeSender> senders;
    private final SecureRandom random = new SecureRandom();

    public EmailVerifyService(EntityManager entities, PasswordEncoder passwords, ObjectProvider<ResetCodeSender> senders) {
        this.entities = entities;
        this.passwords = passwords;
        this.senders = senders;
    }

    public boolean required() {
        return senders.getIfAvailable() != null;
    }

    // Chặn việc nhận xu, đăng truyện với tài khoản chưa xác minh
    public void require(User user) {
        if (required() && !user.isEmailVerified()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, NEED_VERIFY);
        }
    }

    public record Sent(String email, int resendSeconds) {}

    @Transactional
    public Sent send(User user) {
        if (user.isEmailVerified()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email của bạn đã được xác minh.");
        }
        LocalDateTime now = LocalDateTime.now();
        List<EmailVerifyCode> last = entities.createQuery("""
                        select c from EmailVerifyCode c where c.userId = :u order by c.id desc""", EmailVerifyCode.class)
                .setParameter("u", user.getId()).setMaxResults(1).getResultList();
        if (!last.isEmpty() && last.getFirst().getCreatedAt().isAfter(now.minusSeconds(RESEND_SECONDS))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Mã vừa được gửi, chờ một phút rồi gửi lại nhé.");
        }
        entities.createQuery("update EmailVerifyCode c set c.usedAt = :now where c.userId = :u and c.usedAt is null")
                .setParameter("now", now).setParameter("u", user.getId()).executeUpdate();
        String code = "%06d".formatted(random.nextInt(1_000_000));
        var entry = new EmailVerifyCode();
        entry.setUserId(user.getId());
        entry.setCodeHash(passwords.encode(code));
        entry.setCreatedAt(now);
        entry.setExpiresAt(now.plusMinutes(VALID_MINUTES));
        entities.persist(entry);
        ResetCodeSender sender = senders.getIfAvailable();
        if (sender == null) {
            log.warn("Chưa cấu hình gửi email, mã xác minh của {} là {}", user.getUsername(), code);
        } else {
            try {
                sender.sendVerification(user, code, VALID_MINUTES);
            } catch (RuntimeException e) {
                entities.remove(entry);
                log.error("Không gửi được email xác minh cho {}: {}", user.getUsername(), e.getMessage());
                throw new PasswordResetService.MailFailure();
            }
        }
        return new Sent(mask(user.getEmail()), RESEND_SECONDS);
    }

    // Gửi lúc đăng ký: lỗi gửi mail không làm hỏng việc đăng ký, người dùng gửi lại sau được
    @Transactional
    public void sendQuietly(User user) {
        try {
            send(user);
        } catch (RuntimeException e) {
            log.warn("Chưa gửi được mã xác minh lúc đăng ký cho {}", user.getUsername());
        }
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void verify(User user, String rawCode) {
        if (user.isEmailVerified()) return;
        String code = rawCode == null ? "" : rawCode.strip();
        LocalDateTime now = LocalDateTime.now();
        List<EmailVerifyCode> open = entities.createQuery("""
                        select c from EmailVerifyCode c where c.userId = :u and c.usedAt is null order by c.id desc""", EmailVerifyCode.class)
                .setParameter("u", user.getId()).setMaxResults(1).getResultList();
        if (open.isEmpty() || !open.getFirst().getExpiresAt().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã đã hết hạn, bạn gửi lại mã mới nhé.");
        }
        EmailVerifyCode entry = open.getFirst();
        if (!code.matches("\\d{6}") || !passwords.matches(code, entry.getCodeHash())) {
            entry.setAttempts(entry.getAttempts() + 1);
            if (entry.getAttempts() >= MAX_ATTEMPTS) {
                entry.setUsedAt(now);
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nhập sai quá nhiều lần, bạn gửi lại mã mới nhé.");
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã không đúng.");
        }
        entry.setUsedAt(now);
        User managed = entities.find(User.class, user.getId());
        managed.setEmailVerified(true);
    }

    // an***@gmail.com
    static String mask(String email) {
        if (email == null) return null;
        int at = email.indexOf('@');
        if (at <= 0) return email;
        String name = email.substring(0, at);
        String shown = name.length() <= 2 ? name.substring(0, 1) : name.substring(0, 2);
        return shown + "***" + email.substring(at);
    }
}
