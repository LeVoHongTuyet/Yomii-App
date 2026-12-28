package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// GM25: danh sách đọc người dùng tự tạo (vd. "Truyện buồn"). shared = bật link chia sẻ /l/{code}
@Entity
@Table(name = "reading_list", indexes = @Index(name = "idx_reading_list_user", columnList = "user_id"))
public class ReadingList {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(length = 60, nullable = false)
    private String name;

    @Column(length = 300)
    private String description;

    @Column(nullable = false)
    private Boolean shared = false;

    // Mã trong link chia sẻ, tạo một lần và giữ nguyên khi tắt/bật lại
    @Column(length = 16, unique = true, nullable = false)
    private String code;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createAt;

    private LocalDateTime updateAt;

    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isShared() { return Boolean.TRUE.equals(shared); }
    public void setShared(boolean shared) { this.shared = shared; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public LocalDateTime getCreateAt() { return createAt; }
    public LocalDateTime getUpdateAt() { return updateAt; }
    public void setUpdateAt(LocalDateTime updateAt) { this.updateAt = updateAt; }
}
