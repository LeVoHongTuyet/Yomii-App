package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// Lượt dùng mã quà tặng: khóa duy nhất (mã, người dùng) nên mỗi người chỉ dùng một lần
@Entity
@Table(name = "gift_redemption", uniqueConstraints = @UniqueConstraint(name = "uk_gift_redemption",
        columnNames = {"gift_code_id", "user_id"}))
public class GiftRedemption {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "gift_code_id", nullable = false)
    private GiftCode giftCode;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(length = 30)
    private String username;

    private Integer coins;
    private LocalDateTime createAt;

    public GiftRedemption() {}

    public GiftRedemption(GiftCode giftCode, User user) {
        this.giftCode = giftCode;
        this.userId = user.getId();
        this.username = user.getUsername();
        this.coins = giftCode.getCoins();
        this.createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public GiftCode getGiftCode() { return giftCode; }
    public String getUserId() { return userId; }
    public String getUsername() { return username; }
    public Integer getCoins() { return coins; }
    public LocalDateTime getCreateAt() { return createAt; }
}
