package com.yomii_app.backend.dto.api;

import com.yomii_app.backend.entity.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Instant;
import java.time.LocalDate;

public final class AccountDtos {
    private AccountDtos() {}

    public record LoginRequest(
            @NotBlank(message = "Vui lòng nhập tên đăng nhập.") String username,
            @NotBlank(message = "Vui lòng nhập mật khẩu.") String password) {}

    public static final class ProfileRequest {
        @Size(max = 100, message = "Tên tối đa 100 ký tự.")
        private String firstName;
        @Size(max = 100, message = "Họ tối đa 100 ký tự.")
        private String lastName;
        @Past(message = "Ngày sinh phải trước ngày hiện tại.")
        private LocalDate dob;

        private boolean firstNameProvided;
        private boolean lastNameProvided;
        private boolean dobProvided;

        public void setFirstName(String firstName) {
            this.firstName = firstName;
            firstNameProvided = true;
        }

        public void setLastName(String lastName) {
            this.lastName = lastName;
            lastNameProvided = true;
        }

        public void setDob(LocalDate dob) {
            this.dob = dob;
            dobProvided = true;
        }

        public void applyTo(User user) {
            if (firstNameProvided) user.setFirstName(firstName);
            if (lastNameProvided) user.setLastName(lastName);
            if (dobProvided) user.setDob(dob);
        }
    }

    public record PasswordRequest(
            // Tài khoản Google chưa có mật khẩu thì để trống
            String currentPassword,
            @NotBlank(message = "Vui lòng nhập mật khẩu mới.")
            @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự.") String newPassword) {}

    public record Profile(String id, String username, String email, String firstName, String lastName, LocalDate dob,
                          String avatar, String cover, boolean emailVerified,
                          // hasPassword = false: tài khoản tạo bằng Google, chưa đặt mật khẩu
                          boolean hasPassword, boolean google) {
        public static Profile of(User user) {
            return new Profile(user.getId(), user.getUsername(), user.getEmail(), user.getFirstName(),
                    user.getLastName(), user.getDob(), absolute(user.getAvatarImage()), absolute(user.getCoverImage()),
                    user.isEmailVerified(), user.getPassword() != null, user.getGoogleId() != null);
        }

        // Trả địa chỉ đầy đủ để app tải ảnh trực tiếp
        private static String absolute(String url) {
            if (url == null || url.isBlank() || !url.startsWith("/")) return url;
            return ServletUriComponentsBuilder.fromCurrentContextPath().path(url).build().toUriString();
        }
    }

    public record Token(String token, Instant expiresAt, Profile user) {}

    public record ForgotPasswordRequest(
            @NotBlank(message = "Vui lòng nhập email.")
            @Email(message = "Email không hợp lệ.") @Size(max = 255, message = "Email quá dài.") String email) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Vui lòng nhập email.") @Size(max = 255, message = "Email quá dài.") String email,
            @NotBlank(message = "Vui lòng nhập mã gồm 6 số.")
            @Pattern(regexp = "\\s*\\d{6}\\s*", message = "Mã gồm 6 số.") String code,
            @NotBlank(message = "Vui lòng nhập mật khẩu mới.")
            @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự.") String newPassword) {}
}
