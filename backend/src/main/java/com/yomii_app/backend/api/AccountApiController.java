package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.AccountDtos.*;
import com.yomii_app.backend.dto.auth.RegisterRequest;
import com.yomii_app.backend.dto.response.RegisterResponse;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.UserRepository;
import jakarta.validation.Valid;
import com.yomii_app.backend.service.FileUploadService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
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
    private final FileUploadService files;
    private final com.yomii_app.backend.service.UserService userService;
    private final com.yomii_app.backend.repository.PushDeviceRepository pushDevices;
    private final com.yomii_app.backend.service.LoginThrottle throttle;

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.service.EmailVerifyService emailVerify;

    public AccountApiController(UserRepository users, PasswordEncoder passwords, TokenService tokens,
                                FileUploadService files, com.yomii_app.backend.service.UserService userService,
                                com.yomii_app.backend.repository.PushDeviceRepository pushDevices,
                                com.yomii_app.backend.service.LoginThrottle throttle) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.files = files;
        this.userService = userService;
        this.pushDevices = pushDevices;
        this.throttle = throttle;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
        // Tên của tài khoản trong thùng rác cũng không được dùng lại
        if (users.existsByUsernameIgnoreCase(request.username())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên đăng nhập đã được dùng.");
        }
        String email = request.email().strip().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email đã được dùng.");
        }
        var user = new User();
        user.setUsername(request.username());
        user.setEmail(email);
        user.setPassword(encode(request.password()));
        user.setRole("USER");
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setDob(request.dob());
        user.setEmailVerified(false);
        User saved = users.save(user);
        // Gửi luôn mã xác minh; lỗi gửi thì người dùng bấm gửi lại trong Cài đặt
        emailVerify.sendQuietly(saved);
        return new RegisterResponse(saved.getId(), saved.getUsername());
    }

    // Đăng nhập Google: app gửi ID token lấy từ Google, máy chủ kiểm tra rồi trả token Yomii
    public record GoogleRequest(String idToken) {}

    @PostMapping("/auth/google")
    public Token google(@RequestBody(required = false) GoogleRequest request) {
        User user = googleLogin.login(request == null ? null : request.idToken());
        if (user.isLocked()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, user.lockMessage());
        return tokens.issue(user);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.auth.GoogleLoginService googleLogin;

    @PostMapping("/auth/login")
    public Token login(@Valid @RequestBody LoginRequest request) {
        long blocked = throttle.blockedMinutes(request.username());
        if (blocked > 0) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, throttle.message(blocked));
        User user = users.findByUsernameIgnoreCaseAndDeletedAtIsNull(request.username().strip())
                .filter(u -> u.getPassword() != null && matches(request.password(), u.getPassword()))
                .orElse(null);
        if (user == null) {
            throttle.failed(request.username());
            long now = throttle.blockedMinutes(request.username());
            if (now > 0) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, throttle.message(now));
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai tên đăng nhập hoặc mật khẩu.");
        }
        throttle.succeeded(request.username());
        if (user.isLocked()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, user.lockMessage());
        return tokens.issue(user);
    }

    @GetMapping("/profile")
    public Profile profile(Authentication authentication) {
        return Profile.of(current(authentication));
    }

    @PutMapping("/profile")
    public Profile updateProfile(@Valid @RequestBody ProfileRequest request, Authentication authentication) {
        User user = current(authentication);
        request.applyTo(user);
        return Profile.of(users.save(user));
    }

    // Đổi mật khẩu làm token cũ mất hiệu lực nên trả luôn token mới
    @PutMapping("/profile/password")
    public Token changePassword(@Valid @RequestBody PasswordRequest request, Authentication authentication) {
        User user = current(authentication);
        // Tài khoản tạo bằng Google chưa có mật khẩu: đặt mật khẩu lần đầu không cần mật khẩu cũ
        boolean firstPassword = user.getPassword() == null;
        if (!firstPassword && (request.currentPassword() == null || !matches(request.currentPassword(), user.getPassword()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng.");
        }
        if (!firstPassword && request.newPassword().equals(request.currentPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu mới phải khác mật khẩu hiện tại.");
        }
        user.setPassword(encode(request.newPassword()));
        return tokens.issue(users.save(user));
    }

    // GM1: người dùng tự xóa tài khoản. Tài khoản vào thùng rác cùng bình luận, yêu thích, lịch sử đọc;
    // không đăng nhập lại được và admin xóa vĩnh viễn sau.
    public record DeleteAccountRequest(@jakarta.validation.constraints.NotBlank(message = "Vui lòng nhập mật khẩu.") String password) {}

    @DeleteMapping("/profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteAccount(@Valid @RequestBody DeleteAccountRequest request, Authentication authentication) {
        User user = current(authentication);
        if (user.getDeletedAt() != null) return;
        // Tài khoản Google chưa đặt mật khẩu thì xác nhận bằng cách gõ tên đăng nhập
        boolean confirmed = user.getPassword() == null
                ? request.password().strip().equalsIgnoreCase(user.getUsername())
                : matches(request.password(), user.getPassword());
        if (!confirmed) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    user.getPassword() == null ? "Tên đăng nhập không đúng." : "Mật khẩu không đúng.");
        }
        pushDevices.deleteAll(pushDevices.findByUser_Id(user.getId()));
        userService.deleteUser(user.getId());
    }

    // Ảnh đại diện và ảnh bìa: gửi multipart với trường "image", DELETE để gỡ ảnh
    @PostMapping(value = "/profile/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public Profile uploadAvatar(@RequestParam("image") MultipartFile image, Authentication authentication) {
        return replaceImage(current(authentication), image, true);
    }

    @PostMapping(value = "/profile/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public Profile uploadCover(@RequestParam("image") MultipartFile image, Authentication authentication) {
        return replaceImage(current(authentication), image, false);
    }

    @DeleteMapping("/profile/avatar")
    @Transactional
    public Profile removeAvatar(Authentication authentication) {
        return replaceImage(current(authentication), null, true);
    }

    @DeleteMapping("/profile/cover")
    @Transactional
    public Profile removeCover(Authentication authentication) {
        return replaceImage(current(authentication), null, false);
    }

    private Profile replaceImage(User user, MultipartFile image, boolean avatar) {
        String old = avatar ? user.getAvatarImage() : user.getCoverImage();
        String saved = null;
        if (image != null) {
            try {
                saved = files.saveImage(image, avatar ? "avatars" : "backgrounds");
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
            }
        }
        if (avatar) user.setAvatarImage(saved);
        else user.setCoverImage(saved);
        try {
            Profile profile = Profile.of(users.saveAndFlush(user));
            if (old != null) files.deleteImageAfterCommit(old);
            return profile;
        } catch (RuntimeException e) {
            if (saved != null) files.deleteImage(saved);
            throw e;
        }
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
