package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// GM15: lượt thích bình luận, mỗi người một lần
@Entity
@Table(name = "comment_like", uniqueConstraints = @UniqueConstraint(name = "uk_comment_like", columnNames = {"comment_id", "user_id"}))
public class CommentLike {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comment_id", nullable = false)
    private Comment comment;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    private LocalDateTime createAt;

    public CommentLike() {}

    public CommentLike(Comment comment, String userId) {
        this.comment = comment;
        this.userId = userId;
        this.createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
}
