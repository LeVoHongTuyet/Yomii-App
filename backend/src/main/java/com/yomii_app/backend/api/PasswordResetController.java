package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.AccountDtos.ForgotPasswordRequest;
import com.yomii_app.backend.dto.api.AccountDtos.ResetPasswordRequest;
import com.yomii_app.backend.dto.api.AccountDtos.Token;
import com.yomii_app.backend.service.PasswordResetService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

// Quên mật khẩu: POST /auth/password/forgot {email} rồi POST /auth/password/reset {email, code, newPassword}
@RestController
@RequestMapping("/api/v1/auth/password")
public class PasswordResetController {
    private final PasswordResetService resets;
    private final TokenService tokens;

    public PasswordResetController(PasswordResetService resets, TokenService tokens) {
        this.resets = resets;
        this.tokens = tokens;
    }

    @PostMapping("/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> forgot(@Valid @RequestBody ForgotPasswordRequest request) {
        try {
            resets.requestCode(request.email());
        } catch (PasswordResetService.MailFailure e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        }
        return Map.of(
                "message", "Nếu email này đã đăng ký, mã gồm 6 số sẽ được gửi tới email trong ít phút.",
                "validMinutes", PasswordResetService.VALID_MINUTES,
                "resendSeconds", PasswordResetService.RESEND_SECONDS);
    }

    // Đặt lại xong thì đăng nhập luôn bằng token mới
    @PostMapping("/reset")
    public Token reset(@Valid @RequestBody ResetPasswordRequest request) {
        try {
            return tokens.issue(resets.reset(request.email(), request.code(), request.newPassword()));
        } catch (PasswordResetService.ResetException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }
}
