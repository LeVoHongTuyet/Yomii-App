package com.yomii_app.backend.dto.api;

import com.yomii_app.backend.entity.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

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
            @NotBlank(message = "Vui lòng nhập mật khẩu hiện tại.") String currentPassword,
            @NotBlank(message = "Vui lòng nhập mật khẩu mới.")
            @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự.") String newPassword) {}

    // Ngày điểm danh tính theo giờ Việt Nam, tuần bắt đầu từ thứ Hai
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final List<Integer> CHECK_IN_REWARDS = List.of(10, 10, 10, 10, 10, 15, 30);

    public static LocalDate weekStart(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    // days[i]: đã điểm danh ngày thứ i của tuần này (0 = thứ Hai); today: chỉ số của hôm nay
    public record CheckIn(List<Boolean> days, List<Integer> rewards, int today, boolean done) {
        static CheckIn of(User user) {
            LocalDate now = LocalDate.now(ZONE);
            int mask = weekStart(now).equals(user.getCheckInWeek()) ? user.getCheckInMask() : 0;
            int today = now.getDayOfWeek().getValue() - 1;
            List<Boolean> days = new ArrayList<>();
            for (int i = 0; i < 7; i++) days.add((mask & (1 << i)) != 0);
            return new CheckIn(days, CHECK_IN_REWARDS, today, days.get(today));
        }
    }

    public record Profile(String id, String username, String email, String firstName, String lastName, LocalDate dob,
                          String avatar, String cover, int coins, LocalDate vipUntil, CheckIn checkIn) {
        public static Profile of(User user) {
            return new Profile(user.getId(), user.getUsername(), user.getEmail(), user.getFirstName(),
                    user.getLastName(), user.getDob(), absolute(user.getAvatarImage()), absolute(user.getCoverImage()),
                    user.getCoins(), user.getVipUntil(), CheckIn.of(user));
        }

        // Trả địa chỉ đầy đủ để app tải ảnh trực tiếp
        private static String absolute(String url) {
            if (url == null || url.isBlank() || !url.startsWith("/")) return url;
            return ServletUriComponentsBuilder.fromCurrentContextPath().path(url).build().toUriString();
        }
    }

    public record Token(String token, Instant expiresAt, Profile user) {}
}
