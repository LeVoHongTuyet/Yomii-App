package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Điểm danh nhận xu (GM10): mỗi người một lần mỗi ngày (giờ Việt Nam)
@Entity
@Table(name = "daily_checkin", uniqueConstraints = @UniqueConstraint(name = "uk_checkin_user_day",
        columnNames = {"user_id", "checkin_date"}))
public class CheckIn {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "checkin_date", nullable = false)
    private LocalDate day;

    // Số ngày liên tiếp tính cả hôm nay
    private Integer streak;

    private Integer coins;

    @Column(updatable = false)
    private LocalDateTime createAt;

    @PrePersist
    void created() {
        if (createAt == null) createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public LocalDate getDay() { return day; }
    public void setDay(LocalDate day) { this.day = day; }
    public int getStreak() { return streak == null ? 0 : streak; }
    public void setStreak(int streak) { this.streak = streak; }
    public int getCoins() { return coins == null ? 0 : coins; }
    public void setCoins(int coins) { this.coins = coins; }
    public LocalDateTime getCreateAt() { return createAt; }
}
