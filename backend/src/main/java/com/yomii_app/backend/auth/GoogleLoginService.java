package com.yomii_app.backend.auth;

import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.List;

// Đăng nhập Google: tìm theo mã Google, không có thì gắn vào tài khoản cùng email, không có nữa thì tạo tài khoản mới
@Service
public class GoogleLoginService {
    private final GoogleTokenVerifier verifier;
    private final UserRepository users;
    private final EntityManager entities;
    private final SecureRandom random = new SecureRandom();

    public GoogleLoginService(GoogleTokenVerifier verifier, UserRepository users, EntityManager entities) {
        this.verifier = verifier;
        this.users = users;
        this.entities = entities;
    }

    @Transactional
    public User login(String idToken) {
        if (!verifier.enabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Máy chủ chưa bật đăng nhập Google.");
        }
        GoogleTokenVerifier.Identity identity;
        try {
            identity = verifier.verify(idToken);
        } catch (GoogleTokenVerifier.InvalidToken e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, e.getMessage());
        }
        List<User> linked = entities.createQuery("select u from User u where u.googleId = :sub", User.class)
                .setParameter("sub", identity.subject()).getResultList();
        if (!linked.isEmpty()) {
            User user = linked.getFirst();
            if (user.getDeletedAt() != null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản Google này gắn với một tài khoản đã xóa.");
            }
            return user;
        }
        var byEmail = users.findFirstByEmailIgnoreCaseAndDeletedAtIsNull(identity.email());
        if (byEmail.isPresent()) {
            // Google đã xác minh email nên gắn vào tài khoản cùng email và coi email là đã xác minh
            User user = byEmail.get();
            user.setGoogleId(identity.subject());
            if (!user.isEmailVerified()) user.setEmailVerified(true);
            return users.save(user);
        }
        if (users.existsByEmailIgnoreCase(identity.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email này thuộc một tài khoản đã xóa. Liên hệ Yomii để khôi phục.");
        }
        User user = new User();
        user.setUsername(uniqueUsername(identity.email()));
        user.setEmail(identity.email());
        user.setRole("USER");
        user.setGoogleId(identity.subject());
        user.setEmailVerified(true);
        user.setFirstName(trim(identity.givenName(), 50));
        user.setLastName(trim(identity.familyName(), 50));
        if (identity.picture() != null && identity.picture().startsWith("https://") && identity.picture().length() <= 255) {
            user.setAvatarImage(identity.picture());
        }
        return users.save(user);
    }

    // tên đăng nhập từ phần trước @: bỏ dấu, chỉ giữ chữ số và _, trùng thì thêm số
    String uniqueUsername(String email) {
        String base = Normalizer.normalize(email.substring(0, Math.max(email.indexOf('@'), 0)), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D')
                .replaceAll("[^A-Za-z0-9_]", "_").replaceAll("_+", "_").replaceAll("^_|_$", "").toLowerCase();
        if (base.length() < 3) base = base.isEmpty() ? "yomii" : base + "_yomii";
        if (base.length() > 24) base = base.substring(0, 24);
        if (!users.existsByUsernameIgnoreCase(base)) return base;
        for (int i = 0; i < 20; i++) {
            String candidate = base + (1000 + random.nextInt(9000));
            if (!users.existsByUsernameIgnoreCase(candidate)) return candidate;
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Chưa tạo được tên đăng nhập, bạn thử lại nhé.");
    }

    private static String trim(String value, int max) {
        if (value == null) return null;
        String s = value.strip();
        return s.length() > max ? s.substring(0, max) : s;
    }
}
