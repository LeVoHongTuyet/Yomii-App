package com.yomii_app.backend.service;

import com.yomii_app.backend.repository.UserRepository;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

// Đăng nhập trang quản trị: quản trị viên, biên tập viên, kiểm duyệt viên (GA7). Tài khoản đang khóa không vào được (GA3).
@Service
public class AuthService implements UserDetailsService {
    private final UserRepository users;
    private final LoginThrottle throttle;

    public AuthService(UserRepository users, LoginThrottle throttle) {
        this.users = users;
        this.throttle = throttle;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        // C2: đang bị chặn vì sai nhiều lần thì không kiểm tra mật khẩu nữa
        long blocked = throttle.blockedMinutes(username);
        if (blocked > 0) throw new TooManyAttemptsException(throttle.message(blocked));
        var user = users.findByUsernameIgnoreCaseAndDeletedAtIsNull(username.strip())
                .filter(com.yomii_app.backend.entity.User::isStaff)
                .filter(u -> u.getPassword() != null && !u.getPassword().isBlank())
                .orElseThrow(() -> new UsernameNotFoundException("Thông tin đăng nhập không hợp lệ."));
        return org.springframework.security.core.userdetails.User.withUsername(user.getUsername())
                .password(user.getPassword()).roles(user.getRole()).accountLocked(user.isLocked()).build();
    }
}

class TooManyAttemptsException extends LockedException {
    TooManyAttemptsException(String message) { super(message); }
}
