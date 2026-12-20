package com.yomii_app.backend.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegisterRequest(
        @NotBlank(message = "Vui lòng nhập tên đăng nhập.")
        @Pattern(
                regexp = "[a-zA-Z0-9_]{3,30}",
                message = "Tên đăng nhập gồm 3–30 ký tự: chữ, số hoặc dấu _.")
        String username,

        @NotBlank(message = "Vui lòng nhập email.")
        @Email(message = "Email không hợp lệ.")
        @Size(max = 254, message = "Email tối đa 254 ký tự.")
        String email,

        @NotBlank(message = "Vui lòng nhập mật khẩu.")
        @Size(min = 8, max = 72,
                message = "Mật khẩu từ 8 đến 72 ký tự.")
        String password,

        @Size(max = 100, message = "Tên tối đa 100 ký tự.")
        String firstName,

        @Size(max = 100, message = "Họ tối đa 100 ký tự.")
        String lastName,

        @Past(message = "Ngày sinh phải trước ngày hiện tại.")
        LocalDate dob
) {}
