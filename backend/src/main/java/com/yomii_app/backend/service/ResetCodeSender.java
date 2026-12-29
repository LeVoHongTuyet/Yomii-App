package com.yomii_app.backend.service;

import com.yomii_app.backend.entity.User;

// Cách gửi mã đặt lại mật khẩu tới người dùng. Có cấu hình spring.mail.host thì gửi email;
// không có (chạy local) thì PasswordResetService ghi mã ra log để thử.
public interface ResetCodeSender {
    void send(User user, String code, int validMinutes);

    // Mã xác minh email khi đăng ký
    void sendVerification(User user, String code, int validMinutes);
}
