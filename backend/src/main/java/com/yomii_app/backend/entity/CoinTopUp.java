package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

// Một lần nạp xu. Thanh toán hiện là giả lập nên chỉ lưu kết quả để làm phiếu giao dịch.
@Entity
@Table(indexes = @Index(name = "idx_coin_top_up_user", columnList = "user_id, createdAt"))
public class CoinTopUp {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false, unique = true, length = 16)
    private String code;

    @Column(nullable = false, length = 16)
    private String packageId;

    private int coins;
    private int bonus;
    private int price;

    @Column(nullable = false, length = 16)
    private String method;

    @Column(nullable = false)
    private Instant createdAt;

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getPackageId() { return packageId; }
    public void setPackageId(String packageId) { this.packageId = packageId; }
    public int getCoins() { return coins; }
    public void setCoins(int coins) { this.coins = coins; }
    public int getBonus() { return bonus; }
    public void setBonus(int bonus) { this.bonus = bonus; }
    public int getPrice() { return price; }
    public void setPrice(int price) { this.price = price; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
