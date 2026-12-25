package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Chương người đọc đã mở theo từng ngày (giờ Việt Nam): dùng cho nhiệm vụ đọc (GM12) và thống kê đọc (GM19)
@Entity
@Table(name = "daily_read", uniqueConstraints = @UniqueConstraint(name = "uk_daily_read",
        columnNames = {"user_id", "read_date", "chapter_id"}),
        indexes = @Index(name = "idx_daily_read_user_day", columnList = "user_id, read_date"))
public class DailyRead {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "read_date", nullable = false)
    private LocalDate day;

    @Column(name = "chapter_id", nullable = false)
    private Long chapterId;

    @Column(name = "story_id")
    private Long storyId;

    private LocalDateTime createAt;

    public DailyRead() {}

    public DailyRead(String userId, LocalDate day, Long chapterId, Long storyId) {
        this.userId = userId;
        this.day = day;
        this.chapterId = chapterId;
        this.storyId = storyId;
        this.createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public LocalDate getDay() { return day; }
    public Long getChapterId() { return chapterId; }
    public Long getStoryId() { return storyId; }
}
