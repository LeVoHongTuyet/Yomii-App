package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// Thông báo admin đã gửi (GA9), để xem lại lịch sử gửi
@Entity
public class Announcement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 500)
    private String body;

    // Gửi cho người theo dõi truyện này; trống = toàn bộ người dùng
    @ManyToOne
    @JoinColumn(name = "story_id")
    private Story story;

    private Integer recipients;
    private Integer pushed;

    @Column(length = 30)
    private String sentBy;

    @CreationTimestamp
    private LocalDateTime createAt;

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public Story getStory() { return story; }
    public void setStory(Story story) { this.story = story; }
    public Integer getRecipients() { return recipients; }
    public void setRecipients(Integer recipients) { this.recipients = recipients; }
    public Integer getPushed() { return pushed; }
    public void setPushed(Integer pushed) { this.pushed = pushed; }
    public String getSentBy() { return sentBy; }
    public void setSentBy(String sentBy) { this.sentBy = sentBy; }
    public LocalDateTime getCreateAt() { return createAt; }
}
