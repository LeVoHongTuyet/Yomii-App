package com.yomii_app.backend.dto.request;

import java.math.BigDecimal;

public class ChapterCreationRequest {
    private Long storyId;
    private String content;

    private String title;
    private Long chapterNumber;
    private Boolean isPublished;

    // Hẹn giờ đăng (GA5): ô datetime-local gửi dạng 2026-12-24T20:00
    @org.springframework.format.annotation.DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    private java.time.LocalDateTime scheduledAt;

    // Đọc sớm (TT5)
    private Boolean earlyAccess;
    @org.springframework.format.annotation.DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    private java.time.LocalDateTime freeAt;

    public Boolean getEarlyAccess() { return earlyAccess; }
    public void setEarlyAccess(Boolean earlyAccess) { this.earlyAccess = earlyAccess; }
    public java.time.LocalDateTime getFreeAt() { return freeAt; }
    public void setFreeAt(java.time.LocalDateTime freeAt) { this.freeAt = freeAt; }

    public java.time.LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(java.time.LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }
    // Người quản trị đã xác nhận thêm chương vào truyện đã hoàn thành
    private Boolean confirmCompleted;
    // Thêm chương vào truyện đã hoàn thành thì chuyển truyện về Đang cập nhật
    private Boolean reopenStory;

    public Boolean getReopenStory() {
        return reopenStory;
    }

    public void setReopenStory(Boolean reopenStory) {
        this.reopenStory = reopenStory;
    }

    public Boolean getConfirmCompleted() {
        return confirmCompleted;
    }

    public void setConfirmCompleted(Boolean confirmCompleted) {
        this.confirmCompleted = confirmCompleted;
    }

    public Long getStoryId() {
        return storyId;
    }

    public void setStoryId(Long storyId) {
        this.storyId = storyId;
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
}
