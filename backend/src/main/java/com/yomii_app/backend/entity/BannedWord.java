package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// GA14: bình luận có từ trong danh sách này bị ẩn tự động và chờ kiểm duyệt
@Entity
@Table(name = "banned_word", uniqueConstraints = @UniqueConstraint(name = "uk_banned_word", columnNames = "word"))
public class BannedWord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 60, nullable = false)
    private String word;

    @Column(length = 30)
    private String createdBy;

    private LocalDateTime createAt;

    public BannedWord() {}

    public BannedWord(String word, String createdBy) {
        this.word = word;
        this.createdBy = createdBy;
        this.createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getWord() { return word; }
    public String getCreatedBy() { return createdBy; }
    public LocalDateTime getCreateAt() { return createAt; }
}
