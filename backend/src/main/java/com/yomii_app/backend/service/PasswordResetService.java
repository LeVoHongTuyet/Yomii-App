package com.yomii_app.backend.service;

import com.yomii_app.backend.entity.PasswordResetCode;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.PasswordResetCodeRepository;
import com.yomii_app.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

// Quên mật khẩu (F9): gửi mã 6 số tới email đã đăng ký, nhập đúng mã thì đặt mật khẩu mới.
// Đổi mật khẩu làm mọi token cũ mất hiệu lực (TokenService so dấu vân tay mật khẩu).
@Service
public class PasswordResetService {
    public static final int VALID_MINUTES = 15;
    public static final int RESEND_SECONDS = 60;
    public static final int MAX_ATTEMPTS = 5;
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final UserRepository users;
    private final PasswordResetCodeRepository codes;
    private final PasswordEncoder passwords;
    private final ObjectProvider<ResetCodeSender> senders;
    private final SecureRandom random = new SecureRandom();
    private Clock clock = Clock.systemDefaultZone();

    public PasswordResetService(UserRepository users, PasswordResetCodeRepository codes, PasswordEncoder passwords,
                                ObjectProvider<ResetCodeSender> senders) {
        this.users = users;
        this.codes = codes;
        this.passwords = passwords;
        this.senders = senders;
    }

    // Dùng trong test để giả thời gian trôi qua
    void setClock(Clock clock) {
        this.clock = clock;
    }

    public static final class MailFailure extends RuntimeException {
        public MailFailure() {
            super("Chưa gửi được email lúc này. Vui lòng thử lại sau ít phút.");
        }
    }

    public static final class ResetException extends RuntimeException {
        public ResetException(String message) {
            super(message);
        }
    }

    // Luôn im lặng như nhau dù email có tồn tại hay không, để không lộ email nào đã đăng ký.
    @Transactional
    public void requestCode(String rawEmail) {
        LocalDateTime now = LocalDateTime.now(clock);
        codes.deleteExpiredBefore(now.minusDays(1));
        Optional<User> found = users.findFirstByEmailIgnoreCaseAndDeletedAtIsNull(rawEmail.strip());
        if (found.isEmpty()) return;
        User user = found.get();
        boolean tooSoon = codes.findFirstByUserOrderByIdDesc(user)
                .map(last -> last.getCreatedAt().isAfter(now.minusSeconds(RESEND_SECONDS)))
                .orElse(false);
        if (tooSoon) return;
        codes.closeOpenCodes(user, now);
        String code = "%06d".formatted(random.nextInt(1_000_000));
        var entry = new PasswordResetCode();
        entry.setUser(user);
        entry.setCodeHash(passwords.encode(code));
        entry.setCreatedAt(now);
        entry.setExpiresAt(now.plusMinutes(VALID_MINUTES));
        codes.save(entry);
        ResetCodeSender sender = senders.getIfAvailable();
        if (sender != null) {
            try {
                sender.send(user, code, VALID_MINUTES);
            } catch (RuntimeException e) {
                // Bỏ mã vừa tạo để người dùng gửi lại ngay được
                codes.delete(entry);
                log.error("Không gửi được email đặt lại mật khẩu cho {}: {}", user.getUsername(), e.getMessage());
                throw new MailFailure();
            }
        } else {
            // Chưa cấu hình gửi email (chạy local): in mã ra log để thử. Không dùng cách này khi triển khai thật.
            log.warn("Chưa cấu hình spring.mail.host, mã đặt lại mật khẩu của {} là {}", user.getUsername(), code);
        }
    }

    @Transactional(noRollbackFor = ResetException.class)
    public User reset(String rawEmail, String code, String newPassword) {
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > 72) throw new ResetException("Mật khẩu quá dài.");
        LocalDateTime now = LocalDateTime.now(clock);
        User user = users.findFirstByEmailIgnoreCaseAndDeletedAtIsNull(rawEmail.strip())
                .orElseThrow(() -> new ResetException("Mã không đúng hoặc đã hết hạn."));
        PasswordResetCode entry = codes.findFirstByUserAndUsedAtIsNullOrderByIdDesc(user)
                .filter(c -> c.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new ResetException("Mã không đúng hoặc đã hết hạn."));
        if (!passwords.matches(code.strip(), entry.getCodeHash())) {
            entry.setAttempts(entry.getAttempts() + 1);
            if (entry.getAttempts() >= MAX_ATTEMPTS) {
                entry.setUsedAt(now);
                throw new ResetException("Nhập sai mã quá nhiều lần. Vui lòng gửi lại mã mới.");
            }
            throw new ResetException("Mã không đúng hoặc đã hết hạn.");
        }
        entry.setUsedAt(now);
        user.setPassword(passwords.encode(newPassword));
        return users.save(user);
    }
}
