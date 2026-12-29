package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// Cuộc thi viết: tác giả gửi truyện từ startAt tới endAt, bạn đọc bình chọn tới voteEndAt, quản trị viên công bố giải
@Entity
@Table(name = "contest")
public class Contest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 150, nullable = false)
    private String title;

    // Chủ đề ngắn, ví dụ "Mùa hè đầu tiên"
    @Column(length = 200)
    private String theme;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private LocalDateTime startAt;
    @Column(nullable = false)
    private LocalDateTime endAt;
    @Column(nullable = false)
    private LocalDateTime voteEndAt;

    // Xu thưởng giải nhất, nhì, ba (0 = không có giải đó)
    private Integer prize1 = 0;
    private Integer prize2 = 0;
    private Integer prize3 = 0;

    // true: chỉ nhận truyện tạo từ lúc cuộc thi bắt đầu
    private Boolean newStoriesOnly = true;

    private LocalDateTime announcedAt;
    // Quản trị viên hủy cuộc thi
    private LocalDateTime stoppedAt;

    @Column(length = 30)
    private String createdBy;
    private LocalDateTime createAt;

    @PrePersist
    void created() {
        if (createAt == null) createAt = LocalDateTime.now();
    }

    // UPCOMING, OPEN (nhận bài + bình chọn), VOTING (chỉ bình chọn), JUDGING (chờ công bố), ANNOUNCED, STOPPED
    public String phase() {
        return phase(LocalDateTime.now());
    }

    public String phase(LocalDateTime now) {
        if (stoppedAt != null) return "STOPPED";
        if (announcedAt != null) return "ANNOUNCED";
        if (now.isBefore(startAt)) return "UPCOMING";
        if (now.isBefore(endAt)) return "OPEN";
        if (now.isBefore(voteEndAt)) return "VOTING";
        return "JUDGING";
    }

    public String phaseName() {
        return switch (phase()) {
            case "UPCOMING" -> "Sắp mở";
            case "OPEN" -> "Đang nhận bài";
            case "VOTING" -> "Đang bình chọn";
            case "JUDGING" -> "Chờ công bố";
            case "ANNOUNCED" -> "Đã công bố";
            default -> "Đã hủy";
        };
    }

    public int prize(int place) {
        Integer p = place == 1 ? prize1 : place == 2 ? prize2 : place == 3 ? prize3 : null;
        return p == null ? 0 : p;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getTheme() { return theme; }
    public void setTheme(String theme) { this.theme = theme; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public LocalDateTime getStartAt() { return startAt; }
    public void setStartAt(LocalDateTime startAt) { this.startAt = startAt; }
    public LocalDateTime getEndAt() { return endAt; }
    public void setEndAt(LocalDateTime endAt) { this.endAt = endAt; }
    public LocalDateTime getVoteEndAt() { return voteEndAt; }
    public void setVoteEndAt(LocalDateTime voteEndAt) { this.voteEndAt = voteEndAt; }
    public Integer getPrize1() { return prize1; }
    public void setPrize1(Integer prize1) { this.prize1 = prize1; }
    public Integer getPrize2() { return prize2; }
    public void setPrize2(Integer prize2) { this.prize2 = prize2; }
    public Integer getPrize3() { return prize3; }
    public void setPrize3(Integer prize3) { this.prize3 = prize3; }
    public Boolean getNewStoriesOnly() { return newStoriesOnly; }
    public void setNewStoriesOnly(Boolean newStoriesOnly) { this.newStoriesOnly = newStoriesOnly; }
    public LocalDateTime getAnnouncedAt() { return announcedAt; }
    public void setAnnouncedAt(LocalDateTime announcedAt) { this.announcedAt = announcedAt; }
    public LocalDateTime getStoppedAt() { return stoppedAt; }
    public void setStoppedAt(LocalDateTime stoppedAt) { this.stoppedAt = stoppedAt; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreateAt() { return createAt; }
}
