package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// Báo cáo vi phạm một bình luận hoặc một truyện (GM4). Admin xử lý ở trang Báo cáo.
@Entity
public class Report {
    public static final String PENDING = "PENDING";
    public static final String RESOLVED = "RESOLVED";
    public static final String DISMISSED = "DISMISSED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "reporter_id")
    private User reporter;

    // Truyện bị báo cáo, hoặc truyện chứa bình luận bị báo cáo
    @ManyToOne(optional = false)
    @JoinColumn(name = "story_id")
    private Story story;

    // Có khi báo cáo một bình luận
    @ManyToOne
    @JoinColumn(name = "comment_id")
    private Comment comment;

    // Báo cáo một cảm nhận (đánh giá có chữ): id đánh giá và bản chụp nội dung lúc báo cáo
    private Long reviewId;

    @Column(length = 1000)
    private String reviewText;

    @Column(length = 100)
    private String reviewAuthor;

    @Column(nullable = false, length = 40)
    private String reason;

    @Column(length = 255)
    private String note;

    @Column(nullable = false, length = 20)
    private String status = PENDING;

    @CreationTimestamp
    private LocalDateTime createAt;

    private LocalDateTime handledAt;

    // Kết quả xử lý (GA2): admin nào xử lý và ghi chú của họ
    @Column(length = 30)
    private String handledBy;

    @Column(length = 255)
    private String resolution;

    public String getHandledBy() { return handledBy; }
    public void setHandledBy(String handledBy) { this.handledBy = handledBy; }
    public String getResolution() { return resolution; }
    public void setResolution(String resolution) { this.resolution = resolution; }

    public Long getId() { return id; }
    public User getReporter() { return reporter; }
    public void setReporter(User reporter) { this.reporter = reporter; }
    public Story getStory() { return story; }
    public void setStory(Story story) { this.story = story; }
    public Long getReviewId() { return reviewId; }
    public void setReviewId(Long reviewId) { this.reviewId = reviewId; }
    public String getReviewText() { return reviewText; }
    public void setReviewText(String reviewText) { this.reviewText = reviewText; }
    public String getReviewAuthor() { return reviewAuthor; }
    public void setReviewAuthor(String reviewAuthor) { this.reviewAuthor = reviewAuthor; }
    public Comment getComment() { return comment; }
    public void setComment(Comment comment) { this.comment = comment; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreateAt() { return createAt; }
    public LocalDateTime getHandledAt() { return handledAt; }
    public void setHandledAt(LocalDateTime handledAt) { this.handledAt = handledAt; }
}
