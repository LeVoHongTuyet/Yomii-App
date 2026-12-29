package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// Người đọc chặn người khác: không thấy bình luận, trả lời của họ và không nhận thông báo họ trả lời
@Entity
@Table(name = "user_block", uniqueConstraints = @UniqueConstraint(name = "uk_user_block", columnNames = {"blocker_id", "blocked_id"}))
public class UserBlock {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "blocker_id", length = 36, nullable = false)
    private String blockerId;

    @Column(name = "blocked_id", length = 36, nullable = false)
    private String blockedId;

    private LocalDateTime createAt;

    public UserBlock() {}

    public UserBlock(String blockerId, String blockedId) {
        this.blockerId = blockerId;
        this.blockedId = blockedId;
        this.createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getBlockerId() { return blockerId; }
    public String getBlockedId() { return blockedId; }
    public LocalDateTime getCreateAt() { return createAt; }
}
