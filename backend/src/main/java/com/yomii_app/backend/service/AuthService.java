package com.yomii_app.backend.service;

import com.yomii_app.backend.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AuthService implements UserDetailsService {
    private final UserRepository users;

    public AuthService(UserRepository users) { this.users = users; }

    @Override
    public UserDetails loadUserByUsername(String username) {
        var user = users.findByUsernameIgnoreCaseAndDeletedAtIsNull(username.strip())
                .filter(u -> "ADMIN".equals(u.getRole()))
                .filter(u -> u.getPassword() != null && !u.getPassword().isBlank())
                .orElseThrow(() -> new UsernameNotFoundException("Thông tin đăng nhập không hợp lệ."));
        return org.springframework.security.core.userdetails.User.withUsername(user.getUsername())
                .password(user.getPassword()).roles("ADMIN").build();
    }
}
