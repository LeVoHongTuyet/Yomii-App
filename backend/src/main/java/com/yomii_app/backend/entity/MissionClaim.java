package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Lần nhận thưởng nhiệm vụ hằng ngày (GM12): mỗi nhiệm vụ một lần mỗi ngày
@Entity
@Table(name = "mission_claim", uniqueConstraints = @UniqueConstraint(name = "uk_mission_claim",
        columnNames = {"user_id", "mission_date", "mission_key"}))
public class MissionClaim {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "mission_date", nullable = false)
    private LocalDate day;

    @Column(name = "mission_key", length = 20, nullable = false)
    private String key;

    private Integer coins;

    private LocalDateTime createAt;

    public MissionClaim() {}

    public MissionClaim(String userId, LocalDate day, String key, int coins) {
        this.userId = userId;
        this.day = day;
        this.key = key;
        this.coins = coins;
        this.createAt = LocalDateTime.now();
    }

    public String getKey() { return key; }
    public Integer getCoins() { return coins; }
    public LocalDate getDay() { return day; }
}
