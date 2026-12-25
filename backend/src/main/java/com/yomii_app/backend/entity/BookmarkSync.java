package com.yomii_app.backend.entity;

import jakarta.persistence.*;

// GM17: dấu trang lưu trên máy chủ để dùng chung giữa các máy. Bỏ dấu thì giữ dòng với marked = false
// để máy khác biết mà bỏ theo; changedAt (mili giây) lớn hơn thì thắng.
@Entity
@Table(name = "bookmark_sync", uniqueConstraints = @UniqueConstraint(name = "uk_bookmark_sync", columnNames = {"user_id", "chapter_id"}))
public class BookmarkSync {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "story_id", nullable = false)
    private Long storyId;

    @Column(name = "chapter_id", nullable = false)
    private Long chapterId;

    private Boolean marked;

    @Column(length = 255)
    private String note;

    @Column(length = 200)
    private String storyTitle;

    @Column(length = 200)
    private String chapterLabel;

    private Long changedAt;

    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public Long getStoryId() { return storyId; }
    public void setStoryId(Long storyId) { this.storyId = storyId; }
    public Long getChapterId() { return chapterId; }
    public void setChapterId(Long chapterId) { this.chapterId = chapterId; }
    public Boolean getMarked() { return marked; }
    public void setMarked(Boolean marked) { this.marked = marked; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getStoryTitle() { return storyTitle; }
    public void setStoryTitle(String storyTitle) { this.storyTitle = storyTitle; }
    public String getChapterLabel() { return chapterLabel; }
    public void setChapterLabel(String chapterLabel) { this.chapterLabel = chapterLabel; }
    public Long getChangedAt() { return changedAt; }
    public void setChangedAt(Long changedAt) { this.changedAt = changedAt; }
}
