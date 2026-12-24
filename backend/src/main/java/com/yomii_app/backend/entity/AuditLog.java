package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// Nhật ký thao tác trong trang quản trị (GA6): ai làm gì, với cái gì, lúc nào
@Entity
@Table(name = "audit_log", indexes = @Index(name = "idx_audit_created", columnList = "create_at"))
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String actor;

    // Ví dụ "Sửa", "Xóa hẳn", "Khóa"
    @Column(nullable = false, length = 60)
    private String action;

    // Ví dụ "Truyện", "Người dùng"
    @Column(nullable = false, length = 60)
    private String targetType;

    @Column(length = 64)
    private String targetId;

    // Tên dễ đọc của đối tượng lúc thao tác (tên truyện, tên đăng nhập...)
    @Column(length = 255)
    private String targetLabel;

    @CreationTimestamp
    private LocalDateTime createAt;

    public static AuditLog of(String actor, String action, String targetType, String targetId, String targetLabel) {
        AuditLog log = new AuditLog();
        log.actor = actor;
        log.action = action;
        log.targetType = targetType;
        log.targetId = targetId;
        log.targetLabel = targetLabel == null || targetLabel.length() <= 255 ? targetLabel : targetLabel.substring(0, 254) + "…";
        return log;
    }

    public Long getId() { return id; }
    public String getActor() { return actor; }
    public String getAction() { return action; }
    public String getTargetType() { return targetType; }
    public String getTargetId() { return targetId; }
    public String getTargetLabel() { return targetLabel; }
    public LocalDateTime getCreateAt() { return createAt; }
}
