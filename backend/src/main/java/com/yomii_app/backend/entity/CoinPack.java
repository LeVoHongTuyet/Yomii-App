package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// Gói nạp xu (TT2, TT6): trả price đồng được coins xu
@Entity
public class CoinPack {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 60, nullable = false)
    private String name;

    @Column(nullable = false)
    private Long price;

    @Column(nullable = false)
    private Integer coins;

    private Integer sortOrder = 0;
    private Boolean active = true;

    // Khuyến mãi nạp xu (GA12): tặng thêm bonusPercent % xu trong khoảng bonusFrom – bonusUntil
    private Integer bonusPercent;
    private LocalDateTime bonusFrom;
    private LocalDateTime bonusUntil;

    @CreationTimestamp
    private LocalDateTime createAt;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Long getPrice() { return price; }
    public void setPrice(Long price) { this.price = price; }
    public Integer getCoins() { return coins; }
    public void setCoins(Integer coins) { this.coins = coins; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public LocalDateTime getCreateAt() { return createAt; }
    public Integer getBonusPercent() { return bonusPercent; }
    public void setBonusPercent(Integer bonusPercent) { this.bonusPercent = bonusPercent; }
    public LocalDateTime getBonusFrom() { return bonusFrom; }
    public void setBonusFrom(LocalDateTime bonusFrom) { this.bonusFrom = bonusFrom; }
    public LocalDateTime getBonusUntil() { return bonusUntil; }
    public void setBonusUntil(LocalDateTime bonusUntil) { this.bonusUntil = bonusUntil; }

    // Phần trăm tặng thêm đang áp dụng lúc now (0 nếu không có khuyến mãi)
    public int bonusAt(LocalDateTime now) {
        if (bonusPercent == null || bonusPercent <= 0) return 0;
        if (bonusFrom != null && now.isBefore(bonusFrom)) return 0;
        if (bonusUntil != null && !now.isBefore(bonusUntil)) return 0;
        return bonusPercent;
    }

    public boolean isBonusNow() {
        return bonusAt(LocalDateTime.now()) > 0;
    }

    // Số xu nhận được nếu nạp lúc now
    public int coinsAt(LocalDateTime now) {
        return coins + (int) ((long) coins * bonusAt(now) / 100);
    }
}
