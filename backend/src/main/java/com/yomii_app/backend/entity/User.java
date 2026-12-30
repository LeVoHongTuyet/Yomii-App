package com.yomii_app.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
public class User {
    private LocalDateTime deletedAt;
    private Long visitsClearedAt;

    public Long getVisitsClearedAt() { return visitsClearedAt; }
    public void setVisitsClearedAt(Long visitsClearedAt) { this.visitsClearedAt = visitsClearedAt; }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false,unique = true,length = 30)
    private String username;

    // Tài khoản cũ chưa có email nên cột được phép trống
    @Column(unique = true, length = 254)
    private String email;

    @JsonIgnore
    private String password;

    // Ảnh do người dùng tự tải lên, trống khi chưa thêm
    private String avatarImage;
    private String coverImage;

    public String getAvatarImage() { return avatarImage; }

    public void setAvatarImage(String avatarImage) { this.avatarImage = avatarImage; }

    public String getCoverImage() { return coverImage; }

    public void setCoverImage(String coverImage) { this.coverImage = coverImage; }

    @Column(nullable = false)
    private String role = "USER";

    public String getRole() { return role; }

    public void setRole(String role) { this.role = role; }

    private String firstName;
    private String lastName;
    private LocalDate dob;

    // Ví xu và VIP. Cột mới được phép trống để tài khoản cũ vẫn đọc được: trống nghĩa là 0 xu, không VIP
    private Integer coins;
    private LocalDate vipUntil;
    // Điểm danh: thứ Hai của tuần đang tính và các ngày đã điểm danh trong tuần (bit 0 = thứ Hai)
    private LocalDate checkInWeek;
    private Integer checkInMask;

    public int getCoins() { return coins == null ? 0 : coins; }
    public void setCoins(int coins) { this.coins = coins; }

    public LocalDate getVipUntil() { return vipUntil; }
    public void setVipUntil(LocalDate vipUntil) { this.vipUntil = vipUntil; }

    public LocalDate getCheckInWeek() { return checkInWeek; }
    public void setCheckInWeek(LocalDate checkInWeek) { this.checkInWeek = checkInWeek; }

    public int getCheckInMask() { return checkInMask == null ? 0 : checkInMask; }
    public void setCheckInMask(int checkInMask) { this.checkInMask = checkInMask; }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public LocalDate getDob() {
        return dob;
    }

    public void setDob(LocalDate dob) {
        this.dob = dob;
    }
    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }
}
