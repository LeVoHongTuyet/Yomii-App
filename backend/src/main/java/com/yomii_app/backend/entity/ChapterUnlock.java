package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// Chương đọc sớm người dùng đã trả xu để mở (TT3); mở rồi đọc lại không mất xu
@Entity
@Table(name = "chapter_unlock", uniqueConstraints = @UniqueConstraint(name = "uk_unlock_user_chapter",
        columnNames = {"user_id", "chapter_id"}))
public class ChapterUnlock {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chapter_id", nullable = false)
    private Chapter chapter;

    private Integer coins;

    @CreationTimestamp
    private LocalDateTime createAt;

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Chapter getChapter() { return chapter; }
    public void setChapter(Chapter chapter) { this.chapter = chapter; }
    public Integer getCoins() { return coins; }
    public void setCoins(Integer coins) { this.coins = coins; }
    public LocalDateTime getCreateAt() { return createAt; }
}
