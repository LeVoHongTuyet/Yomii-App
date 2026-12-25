package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// GA16: người dùng báo nạp tiền mà chưa nhận xu; admin đối chiếu VNPay rồi cộng xu hoặc từ chối
@Entity
@Table(name = "topup_complaint", indexes = @Index(name = "idx_complaint_status", columnList = "status, create_at"))
public class TopupComplaint {
    public static final String OPEN = "OPEN";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", length = 36)
    private String userId;

    @Column(length = 30)
    private String username;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false)
    private CoinTransaction transaction;

    @Column(length = 500, nullable = false)
    private String message;

    @Column(length = 10, nullable = false)
    private String status = OPEN;

    @Column(length = 255)
    private String reply;

    @Column(length = 30)
    private String handledBy;

    private LocalDateTime handledAt;

    @Column(name = "create_at")
    private LocalDateTime createAt;

    @PrePersist
    void created() {
        if (createAt == null) createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public CoinTransaction getTransaction() { return transaction; }
    public void setTransaction(CoinTransaction transaction) { this.transaction = transaction; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getReply() { return reply; }
    public void setReply(String reply) { this.reply = reply; }
    public String getHandledBy() { return handledBy; }
    public void setHandledBy(String handledBy) { this.handledBy = handledBy; }
    public LocalDateTime getHandledAt() { return handledAt; }
    public void setHandledAt(LocalDateTime handledAt) { this.handledAt = handledAt; }
    public LocalDateTime getCreateAt() { return createAt; }

    public String statusName() {
        return switch (status) {
            case APPROVED -> "Đã cộng xu";
            case REJECTED -> "Từ chối";
            default -> "Chờ xử lý";
        };
    }
}
