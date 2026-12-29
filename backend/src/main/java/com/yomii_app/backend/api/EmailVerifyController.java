package com.yomii_app.backend.api;

import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.service.EmailVerifyService;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

// Xác minh email: xem trạng thái, gửi mã, nhập mã
@RestController
@RequestMapping("/api/v1/profile/email")
public class EmailVerifyController {
    private final EmailVerifyService verify;
    private final EntityManager entities;

    public EmailVerifyController(EmailVerifyService verify, EntityManager entities) {
        this.verify = verify;
        this.entities = entities;
    }

    // required = false khi máy chủ chưa cấu hình gửi email (không bắt buộc xác minh)
    public record State(String email, boolean verified, boolean required) {}
    public record CodeRequest(String code) {}

    @GetMapping
    public State state(Authentication authentication) {
        User user = me(authentication);
        return new State(user.getEmail(), user.isEmailVerified(), verify.required());
    }

    @PostMapping("/send-code")
    public EmailVerifyService.Sent send(Authentication authentication) {
        return verify.send(me(authentication));
    }

    @PostMapping("/verify")
    public State confirm(Authentication authentication, @RequestBody(required = false) CodeRequest body) {
        User user = me(authentication);
        verify.verify(user, body == null ? null : body.code());
        User fresh = entities.find(User.class, user.getId());
        return new State(fresh.getEmail(), fresh.isEmailVerified(), verify.required());
    }

    private User me(Authentication authentication) {
        User user = entities.find(User.class, authentication.getName());
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại.");
        }
        return user;
    }
}
