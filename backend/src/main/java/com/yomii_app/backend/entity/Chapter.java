package com.yomii_app.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Lob;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
public class Chapter {
    private LocalDateTime deletedAt;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;



    @ManyToOne //nhiều chương thuộc cùng 1 truyện
    @JoinColumn(name = "story_id")
    private Story story; //liên kết với bảng Story

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String content;

    private String title;


    private Long chapterNumber;

    private Boolean isPublished;

    @CreationTimestamp
    private LocalDateTime createAt;

    @UpdateTimestamp
    private LocalDateTime updateAt;

    // Lần đầu chương được đăng (F11). Chương đăng trước khi có cột này được ChapterPublishBackfill điền.
    private LocalDateTime publishedAt;

    // Lúc đã báo chương mới cho người yêu thích truyện (F11); null = chưa báo
    private LocalDateTime notifiedAt;

    // Hẹn giờ đăng (GA5): chương để nháp tới giờ này thì tự đăng
    private LocalDateTime scheduledAt;

    // Chương tác giả (người đọc) tự đăng: DRAFT, PENDING, APPROVED, REJECTED; null = admin đăng
    @Column(length = 12)
    private String review;
    private String reviewNote;
    private LocalDateTime submittedAt;

    public String getReview() { return review; }
    public void setReview(String review) { this.review = review; }
    public String getReviewNote() { return reviewNote; }
    public void setReviewNote(String reviewNote) { this.reviewNote = reviewNote; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }

    // Đọc sớm (TT3, TT5): trước freeAt phải trả coinPrice xu mới đọc được; tới freeAt thì mở miễn phí
    private Boolean earlyAccess;
    private Integer coinPrice;
    private LocalDateTime freeAt;

    public Boolean getEarlyAccess() { return earlyAccess; }
    public void setEarlyAccess(Boolean earlyAccess) { this.earlyAccess = earlyAccess; }
    public Integer getCoinPrice() { return coinPrice; }
    public void setCoinPrice(Integer coinPrice) { this.coinPrice = coinPrice; }
    public LocalDateTime getFreeAt() { return freeAt; }
    public void setFreeAt(LocalDateTime freeAt) { this.freeAt = freeAt; }

    // Đang khóa với người chưa mở (chưa tính người đã trả xu)
    // 5 chương đầu của mọi truyện luôn miễn phí, không bật đọc sớm được
    public static final int FREE_CHAPTERS = 5;
    // Mọi chương đọc sớm đều mở khóa với cùng một giá
    public static final int UNLOCK_PRICE = 50;

    public boolean isPaidNow() {
        return paidNow(chapterNumber, earlyAccess, freeAt, LocalDateTime.now());
    }

    public static boolean paidNow(Long number, Boolean early, LocalDateTime freeAt, LocalDateTime now) {
        return (number == null || number > FREE_CHAPTERS) && Boolean.TRUE.equals(early)
                && freeAt != null && now.isBefore(freeAt);
    }

    // Giờ tác giả muốn đăng (chương tác giả tự đăng); duyệt xong mới thành scheduledAt
    private LocalDateTime wantedAt;

    public LocalDateTime getWantedAt() { return wantedAt; }
    public void setWantedAt(LocalDateTime wantedAt) { this.wantedAt = wantedAt; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }

    @jakarta.persistence.PrePersist
    @jakarta.persistence.PreUpdate
    void stampPublished() {
        if (Boolean.TRUE.equals(isPublished) && publishedAt == null) {
            publishedAt = LocalDateTime.now();
        }
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    public LocalDateTime getNotifiedAt() {
        return notifiedAt;
    }

    public void setNotifiedAt(LocalDateTime notifiedAt) {
        this.notifiedAt = notifiedAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Story getStory() {
        return story;
    }

    public void setStory(Story story) {
        this.story = story;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Long getChapterNumber() {
        return chapterNumber;
    }

    public void setChapterNumber(Long chapterNumber) {
        this.chapterNumber = chapterNumber;
    }

    public Boolean getPublished() {
        return isPublished;
    }

    public void setPublished(Boolean published) {
        isPublished = published;
    }

    public LocalDateTime getCreateAt() {
        return createAt;
    }

    public void setCreateAt(LocalDateTime createAt) {
        this.createAt = createAt;
    }

    public LocalDateTime getUpdateAt() {
        return updateAt;
    }

    public void setUpdateAt(LocalDateTime updateAt) {
        this.updateAt = updateAt;
    }
    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }
}
