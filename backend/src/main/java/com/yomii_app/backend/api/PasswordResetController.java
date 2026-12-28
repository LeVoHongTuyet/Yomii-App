package com.yomii_app.backend.api;

import com.yomii_app.backend.entity.PasswordReset;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.PasswordResetRepository;
import com.yomii_app.backend.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

// Quên mật khẩu: gửi mã 6 số qua email -> nhập đúng mã thì nhận token -> dùng token đặt mật khẩu mới.
// Đổi mật khẩu làm mọi token đăng nhập cũ mất hiệu lực (xem TokenService), nên các thiết bị khác bị đăng xuất.
@RestController
@RequestMapping("/api/v1/auth/password-reset")
public class PasswordResetController {
    static final Duration CODE_LIFETIME = Duration.ofMinutes(5);
    static final Duration RESEND_AFTER = Duration.ofSeconds(60);
    static final Duration TOKEN_LIFETIME = Duration.ofMinutes(10);
    static final int MAX_ATTEMPTS = 5;

    private static final Logger log = LoggerFactory.getLogger(PasswordResetController.class);
    private static final SecureRandom random = new SecureRandom();

    private final UserRepository users;
    private final PasswordResetRepository resets;
    private final PasswordResetMailer mailer;
    private final PasswordEncoder passwords;

    public PasswordResetController(UserRepository users, PasswordResetRepository resets,
                                   PasswordResetMailer mailer, PasswordEncoder passwords) {
        this.users = users;
        this.resets = resets;
        this.mailer = mailer;
        this.passwords = passwords;
    }

    public record CodeRequest(
            @NotBlank(message = "Vui lòng nhập email.")
            @Email(message = "Email không hợp lệ.")
            @Size(max = 254, message = "Email tối đa 254 ký tự.") String email) {}

    public record CodeSent(long expiresIn, long resendAfter) {}

    public record VerifyRequest(
            @NotBlank(message = "Vui lòng nhập email.") String email,
            @NotBlank(message = "Vui lòng nhập mã xác nhận.") String code) {}

    public record Verified(String resetToken, long expiresIn) {}

    public record ConfirmRequest(
            @NotBlank(message = "Phiên đặt lại mật khẩu không hợp lệ.") String resetToken,
            @NotBlank(message = "Vui lòng nhập mật khẩu mới.")
            @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự.") String password) {}

    // Trả cùng một kết quả dù email có tài khoản hay không, để không lộ email nào đã đăng ký
    @PostMapping
    public CodeSent sendCode(@Valid @RequestBody CodeRequest request) {
        Instant now = Instant.now();
        User user = users.findByEmailIgnoreCaseAndDeletedAtIsNull(normalize(request.email())).orElse(null);
        if (user == null) return new CodeSent(CODE_LIFETIME.toSeconds(), RESEND_AFTER.toSeconds());

        var last = resets.findFirstByUserOrderByIdDesc(user).orElse(null);
        if (last != null && last.getCreatedAt().plus(RESEND_AFTER).isAfter(now)) {
            long wait = Duration.between(now, last.getCreatedAt().plus(RESEND_AFTER)).toSeconds() + 1;
            return new CodeSent(Math.max(0, Duration.between(now, last.getCodeExpiresAt()).toSeconds()), wait);
        }

        String code = "%06d".formatted(random.nextInt(1_000_000));
        var reset = new PasswordReset();
        reset.setUser(user);
        reset.setCodeHash(hash(user.getId() + ":" + code));
        reset.setCreatedAt(now);
        reset.setCodeExpiresAt(now.plus(CODE_LIFETIME));
        resets.save(reset);
        try {
            mailer.sendCode(user.getEmail(), user.getUsername(), code, CODE_LIFETIME.toMinutes());
        } catch (MailException e) {
            log.error("Không gửi được mail đặt lại mật khẩu", e);
            resets.delete(reset);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Không gửi được email xác nhận lúc này. Vui lòng thử lại sau.");
        }
        // Chỉ bỏ mã cũ khi mã mới đã gửi được, để gửi lại thất bại thì mã cũ vẫn dùng tiếp được
        resets.deleteByUserAndIdNot(user, reset.getId());
        return new CodeSent(CODE_LIFETIME.toSeconds(), RESEND_AFTER.toSeconds());
    }

    @PostMapping("/verify")
    public Verified verify(@Valid @RequestBody VerifyRequest request) {
        Instant now = Instant.now();
        PasswordReset reset = users.findByEmailIgnoreCaseAndDeletedAtIsNull(normalize(request.email()))
                .flatMap(resets::findFirstByUserOrderByIdDesc)
                .orElseThrow(() -> bad("Mã xác nhận không đúng hoặc đã hết hạn."));
        if (reset.getAttempts() >= MAX_ATTEMPTS) {
            throw bad("Bạn đã nhập sai quá nhiều lần. Vui lòng gửi lại mã mới.");
        }
        if (!reset.getCodeExpiresAt().isAfter(now)) {
            throw bad("Mã xác nhận đã hết hạn. Vui lòng gửi lại mã mới.");
        }
        String expected = reset.getCodeHash();
        String actual = hash(reset.getUser().getId() + ":" + request.code().strip());
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
            reset.setAttempts(reset.getAttempts() + 1);
            resets.save(reset);
            int left = MAX_ATTEMPTS - reset.getAttempts();
            throw bad(left > 0
                    ? "Mã xác nhận không đúng. Bạn còn " + left + " lần thử."
                    : "Bạn đã nhập sai quá nhiều lần. Vui lòng gửi lại mã mới.");
        }

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        // Mã đã dùng thì không nhập lại được nữa
        reset.setCodeExpiresAt(now);
        reset.setTokenHash(hash(token));
        reset.setTokenExpiresAt(now.plus(TOKEN_LIFETIME));
        resets.save(reset);
        return new Verified(token, TOKEN_LIFETIME.toSeconds());
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@Valid @RequestBody ConfirmRequest request) {
        PasswordReset reset = resets.findByTokenHash(hash(request.resetToken().strip()))
                .filter(r -> r.getTokenExpiresAt() != null && r.getTokenExpiresAt().isAfter(Instant.now()))
                .filter(r -> r.getUser().getDeletedAt() == null)
                .orElseThrow(() -> bad("Phiên đặt lại mật khẩu đã hết hạn. Vui lòng làm lại từ đầu."));
        User user = reset.getUser();
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw bad("Mật khẩu quá dài.");
        }
        if (user.getPassword() != null && passwords.matches(request.password(), user.getPassword())) {
            throw bad("Mật khẩu mới phải khác mật khẩu cũ.");
        }
        user.setPassword(passwords.encode(request.password()));
        users.save(user);
        resets.deleteByUser(user);
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase();
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
