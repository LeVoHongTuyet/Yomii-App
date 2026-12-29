package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// Mỗi bạn đọc bình chọn 1 truyện trong mỗi cuộc thi (đổi được tới khi hết hạn bình chọn)
@Entity
@Table(name = "contest_vote", uniqueConstraints = @UniqueConstraint(name = "uk_contest_vote", columnNames = {"contest_id", "user_id"}))
public class ContestVote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "contest_id", nullable = false)
    private Long contestId;

    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    private LocalDateTime createAt;

    protected ContestVote() {}

    public ContestVote(Long contestId, Long entryId, String userId) {
        this.contestId = contestId;
        this.entryId = entryId;
        this.userId = userId;
    }

    @PrePersist
    void created() {
        if (createAt == null) createAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getContestId() { return contestId; }
    public Long getEntryId() { return entryId; }
    public void setEntryId(Long entryId) { this.entryId = entryId; this.createAt = LocalDateTime.now(); }
    public String getUserId() { return userId; }
}
