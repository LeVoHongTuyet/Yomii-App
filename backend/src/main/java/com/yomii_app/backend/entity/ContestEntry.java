package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// Một truyện dự thi. place = 1, 2, 3 khi đạt giải
@Entity
@Table(name = "contest_entry", uniqueConstraints = @UniqueConstraint(name = "uk_contest_entry", columnNames = {"contest_id", "story_id"}))
public class ContestEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contest_id")
    private Contest contest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_id")
    private Story story;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    private Integer place;
    private LocalDateTime createAt;

    protected ContestEntry() {}

    public ContestEntry(Contest contest, Story story, String userId) {
        this.contest = contest;
        this.story = story;
        this.userId = userId;
    }

    @PrePersist
    void created() {
        if (createAt == null) createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Contest getContest() { return contest; }
    public Story getStory() { return story; }
    public String getUserId() { return userId; }
    public Integer getPlace() { return place; }
    public void setPlace(Integer place) { this.place = place; }
    public LocalDateTime getCreateAt() { return createAt; }
}
