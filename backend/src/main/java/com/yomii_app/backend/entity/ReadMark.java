package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// GM17: chương đã đọc xong (dấu tích trong danh sách chương), lưu trên máy chủ
@Entity
@Table(name = "read_mark", uniqueConstraints = @UniqueConstraint(name = "uk_read_mark", columnNames = {"user_id", "chapter_id"}),
        indexes = @Index(name = "idx_read_mark_story", columnList = "user_id, story_id"))
public class ReadMark {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "story_id", nullable = false)
    private Long storyId;

    @Column(name = "chapter_id", nullable = false)
    private Long chapterId;

    private LocalDateTime createAt;

    public ReadMark() {}

    public ReadMark(String userId, Long storyId, Long chapterId) {
        this.userId = userId;
        this.storyId = storyId;
        this.chapterId = chapterId;
        this.createAt = LocalDateTime.now();
    }

    public Long getChapterId() { return chapterId; }
}
