package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.AccountDtos.*;
import com.yomii_app.backend.dto.auth.RegisterRequest;
import com.yomii_app.backend.dto.response.RegisterResponse;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.UserRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1")
public class AccountApiController {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;

    public AccountApiController(UserRepository users, PasswordEncoder passwords, TokenService tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
        // Tên của tài khoản trong thùng rác cũng không được dùng lại
        if (users.existsByUsernameIgnoreCase(request.username())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên đăng nhập đã được dùng.");
        }
        var user = new User();
        user.setUsername(request.username());
        user.setPassword(encode(request.password()));
        user.setRole("USER");
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setDob(request.dob());
        User saved = users.save(user);
        return new RegisterResponse(saved.getId(), saved.getUsername());
    }

    @PostMapping("/auth/login")
    public Token login(@Valid @RequestBody LoginRequest request) {
        User user = users.findByUsernameIgnoreCaseAndDeletedAtIsNull(request.username().strip())
                .filter(u -> u.getPassword() != null && matches(request.password(), u.getPassword()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Sai tên đăng nhập hoặc mật khẩu."));
        return tokens.issue(user);
    }

    @GetMapping("/profile")
    public Profile profile(Authentication authentication) {
        return Profile.of(current(authentication));
    }

    @PutMapping("/profile")
    public Profile updateProfile(@Valid @RequestBody ProfileRequest request, Authentication authentication) {
        User user = current(authentication);
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setDob(request.dob());
        return Profile.of(users.save(user));
    }

    // Đổi mật khẩu làm token cũ mất hiệu lực nên trả luôn token mới
    @PutMapping("/profile/password")
    public Token changePassword(@Valid @RequestBody PasswordRequest request, Authentication authentication) {
        User user = current(authentication);
        if (!matches(request.currentPassword(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng.");
        }
        user.setPassword(encode(request.newPassword()));
        return tokens.issue(users.save(user));
    }

    private User current(Authentication authentication) {
        return users.findById(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại."));
    }

    // BCrypt chỉ nhận tối đa 72 byte, chữ có dấu chiếm nhiều byte hơn
    private boolean fits(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private String encode(String password) {
        if (!fits(password)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu quá dài.");
        }
        return passwords.encode(password);
    }

    private boolean matches(String raw, String encoded) {
        return fits(raw) && passwords.matches(raw, encoded);
    }
}
