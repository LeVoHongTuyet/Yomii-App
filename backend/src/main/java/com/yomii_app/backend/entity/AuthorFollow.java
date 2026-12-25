package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// GM18: theo dõi tác giả (theo tên tác giả của truyện) để nhận tin khi có truyện mới
@Entity
@Table(name = "author_follow", uniqueConstraints = @UniqueConstraint(name = "uk_author_follow", columnNames = {"user_id", "author_key"}))
public class AuthorFollow {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    // Tên tác giả viết thường, bỏ khoảng trắng thừa: để so khớp
    @Column(name = "author_key", length = 150, nullable = false)
    private String authorKey;

    @Column(length = 150)
    private String authorName;

    private LocalDateTime createAt;

    public AuthorFollow() {}

    public AuthorFollow(String userId, String authorKey, String authorName) {
        this.userId = userId;
        this.authorKey = authorKey;
        this.authorName = authorName;
        this.createAt = LocalDateTime.now();
    }

    public String getUserId() { return userId; }
    public String getAuthorKey() { return authorKey; }
    public String getAuthorName() { return authorName; }
}
