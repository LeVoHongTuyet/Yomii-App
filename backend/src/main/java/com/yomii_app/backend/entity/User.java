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

    // Vai trò trong trang quản trị (GA7). USER là người đọc, không vào được trang quản trị.
    public static final String ADMIN = "ADMIN";
    public static final String EDITOR = "EDITOR";
    public static final String MODERATOR = "MODERATOR";
    public static final String USER = "USER";

    public boolean isStaff() {
        return ADMIN.equals(role) || EDITOR.equals(role) || MODERATOR.equals(role);
    }

    // Ngày tạo tài khoản, dùng cho thống kê (GA1). Tài khoản tạo trước khi có cột này để trống.
    // Cho phép trống vì bảng user đã có dữ liệu (@CreationTimestamp sẽ tạo cột NOT NULL và thêm cột thất bại)
    @Column(updatable = false)
    private LocalDateTime createAt;

    @PrePersist
    void stampCreateAt() {
        if (createAt == null) createAt = LocalDateTime.now();
    }

    public LocalDateTime getCreateAt() { return createAt; }

    // Ví xu (TT1). Cột mới nên cho phép trống; trống = 0 xu
    private Long coins;

    public long getCoins() { return coins == null ? 0 : coins; }
    public void setCoins(long coins) { this.coins = coins; }

    // Khóa tài khoản (GA3): khóa đến lockedUntil; khóa hẳn thì lockedUntil = PERMANENT
    public static final LocalDateTime PERMANENT = LocalDateTime.of(9999, 12, 31, 0, 0);
    private LocalDateTime lockedUntil;
    @Column(length = 255)
    private String lockReason;

    public LocalDateTime getLockedUntil() { return lockedUntil; }
    public void setLockedUntil(LocalDateTime lockedUntil) { this.lockedUntil = lockedUntil; }
    public String getLockReason() { return lockReason; }
    public void setLockReason(String lockReason) { this.lockReason = lockReason; }

    public boolean isLocked() {
        return lockedUntil != null && lockedUntil.isAfter(LocalDateTime.now());
    }

    public boolean isLockedForever() {
        return lockedUntil != null && !lockedUntil.isBefore(PERMANENT);
    }

    // Câu báo cho người bị khóa khi đăng nhập
    public String lockMessage() {
        String until = isLockedForever() ? "Tài khoản đã bị khóa vĩnh viễn."
                : "Tài khoản bị khóa đến " + lockedUntil.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")) + ".";
        return lockReason == null || lockReason.isBlank() ? until : until + " Lý do: " + lockReason;
    }

    // GM23: gói tháng VIP, đọc mọi chương đọc sớm không tốn xu tới vipUntil
    private LocalDateTime vipUntil;

    public LocalDateTime getVipUntil() { return vipUntil; }
    public void setVipUntil(LocalDateTime vipUntil) { this.vipUntil = vipUntil; }

    public boolean isVip() {
        return vipUntil != null && vipUntil.isAfter(LocalDateTime.now());
    }

    // GM27: huy hiệu chọn hiện cạnh tên khi bình luận; trống = tự chọn huy hiệu cao nhất
    @Column(length = 20)
    private String featuredBadge;

    public String getFeaturedBadge() { return featuredBadge; }
    public void setFeaturedBadge(String featuredBadge) { this.featuredBadge = featuredBadge; }

    // Người đọc tự đăng truyện: bút danh (null = chưa là tác giả), lúc đăng ký, bị khóa quyền tác giả
    @Column(length = 40)
    private String penName;
    private LocalDateTime writerSince;
    private Boolean writerBanned;

    public String getPenName() { return penName; }
    public void setPenName(String penName) { this.penName = penName; }
    public LocalDateTime getWriterSince() { return writerSince; }
    public void setWriterSince(LocalDateTime writerSince) { this.writerSince = writerSince; }
    public boolean isWriterBanned() { return Boolean.TRUE.equals(writerBanned); }
    public void setWriterBanned(boolean writerBanned) { this.writerBanned = writerBanned; }

    // false = tài khoản mới chưa xác minh email; null = tài khoản cũ (trước khi có xác minh) hoặc đăng nhập Google, coi như đã xác minh
    private Boolean emailVerified;

    // Mã tài khoản Google (sub) khi đăng nhập bằng Google
    @Column(unique = true, length = 64)
    private String googleId;

    public String getGoogleId() { return googleId; }
    public void setGoogleId(String googleId) { this.googleId = googleId; }

    public boolean isEmailVerified() { return !Boolean.FALSE.equals(emailVerified); }
    public void setEmailVerified(Boolean emailVerified) { this.emailVerified = emailVerified; }
    public boolean isWriter() { return penName != null && !penName.isBlank(); }
}
