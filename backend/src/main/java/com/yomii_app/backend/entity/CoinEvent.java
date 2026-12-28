package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// GA19: sự kiện nhân xu. Trong khung giờ [startAt, endAt) điểm danh và nhiệm vụ thưởng gấp multiplier lần.
@Entity
@Table(name = "coin_event", indexes = @Index(name = "idx_coin_event_time", columnList = "start_at, end_at"))
public class CoinEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 80, nullable = false)
    private String name;

    @Column(nullable = false)
    private Integer multiplier = 2;

    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false)
    private LocalDateTime endAt;

    @Column(length = 100)
    private String createdBy;

    private LocalDateTime createAt;

    @PrePersist
    void onCreate() {
        if (createAt == null) createAt = LocalDateTime.now();
    }

    public boolean activeAt(LocalDateTime time) {
        return !time.isBefore(startAt) && time.isBefore(endAt);
    }

    public boolean upcomingAt(LocalDateTime time) {
        return time.isBefore(startAt);
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getMultiplier() { return multiplier; }
    public void setMultiplier(Integer multiplier) { this.multiplier = multiplier; }
    public LocalDateTime getStartAt() { return startAt; }
    public void setStartAt(LocalDateTime startAt) { this.startAt = startAt; }
    public LocalDateTime getEndAt() { return endAt; }
    public void setEndAt(LocalDateTime endAt) { this.endAt = endAt; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreateAt() { return createAt; }
}
