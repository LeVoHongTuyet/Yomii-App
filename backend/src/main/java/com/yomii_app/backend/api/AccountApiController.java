package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.AccountDtos.*;
import static com.yomii_app.backend.dto.api.AccountDtos.*;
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
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1")
public class AccountApiController {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final FileUploadService files;

    public AccountApiController(UserRepository users, PasswordEncoder passwords, TokenService tokens,
                                FileUploadService files) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.files = files;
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
        request.applyTo(user);
        return Profile.of(users.save(user));
    }

    // Điểm danh mỗi ngày một lần, nhận số xu theo thứ trong tuần
    @PostMapping("/profile/check-in")
    @Transactional
    public Profile checkIn(Authentication authentication) {
        User user = users.findLockedById(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại."));
        LocalDate today = LocalDate.now(ZONE);
        LocalDate week = weekStart(today);
        int mask = week.equals(user.getCheckInWeek()) ? user.getCheckInMask() : 0;
        int day = today.getDayOfWeek().getValue() - 1;
        if ((mask & (1 << day)) != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hôm nay bạn đã điểm danh rồi.");
        }
        user.setCheckInWeek(week);
        user.setCheckInMask(mask | (1 << day));
        user.setCoins(user.getCoins() + CHECK_IN_REWARDS.get(day));
        return Profile.of(users.save(user));
    }

    // Đổi mật khẩu làm token cũ mất hiệu lực nên trả luôn token mới
    @PutMapping("/profile/password")
    public Token changePassword(@Valid @RequestBody PasswordRequest request, Authentication authentication) {
        User user = current(authentication);
        if (!matches(request.currentPassword(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng.");
        }
        if (request.newPassword().equals(request.currentPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu mới phải khác mật khẩu hiện tại.");
        }
        user.setPassword(encode(request.newPassword()));
        return tokens.issue(users.save(user));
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
