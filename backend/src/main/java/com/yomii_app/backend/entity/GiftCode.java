package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// Mã quà tặng (GA11): nhập mã trong Ví xu để nhận xu (GM14). Mỗi tài khoản dùng một mã một lần.
@Entity
@Table(name = "gift_code", uniqueConstraints = @UniqueConstraint(name = "uk_gift_code", columnNames = "code"))
public class GiftCode {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 30, nullable = false)
    private String code;

    @Column(nullable = false)
    private Integer coins;

    // null = không giới hạn lượt
    private Integer maxUses;

    @Column(nullable = false)
    private Integer usedCount = 0;

    private LocalDateTime expiresAt;
    private Boolean active = true;

    @Column(length = 120)
    private String note;

    @Column(length = 30)
    private String createdBy;

    private LocalDateTime createAt;

    @PrePersist
    void created() {
        if (createAt == null) createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public Integer getCoins() { return coins; }
    public void setCoins(Integer coins) { this.coins = coins; }
    public Integer getMaxUses() { return maxUses; }
    public void setMaxUses(Integer maxUses) { this.maxUses = maxUses; }
    public Integer getUsedCount() { return usedCount; }
    public void setUsedCount(Integer usedCount) { this.usedCount = usedCount; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreateAt() { return createAt; }

    public boolean isExpired() {
        return expiresAt != null && !LocalDateTime.now().isBefore(expiresAt);
    }

    public boolean isUsedUp() {
        return maxUses != null && usedCount >= maxUses;
    }
}
