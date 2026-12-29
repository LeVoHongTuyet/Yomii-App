package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

// Điểm 1–5 sao của một người đọc cho một truyện (GM2). Mỗi người chấm một truyện một lần, chấm lại thì đổi điểm.
@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_rating_user_story", columnNames = {"user_id", "story_id"}))
public class Rating {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(optional = false)
    @JoinColumn(name = "story_id")
    private Story story;

    @Column(nullable = false)
    private Integer score;

    // Cảm nhận viết kèm số sao, không bắt buộc
    @Column(length = 1000)
    private String review;

    @CreationTimestamp
    private LocalDateTime createAt;

    @UpdateTimestamp
    private LocalDateTime updateAt;

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Story getStory() { return story; }
    public void setStory(Story story) { this.story = story; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    public String getReview() { return review; }
    public void setReview(String review) { this.review = review; }
    public LocalDateTime getCreateAt() { return createAt; }
    public LocalDateTime getUpdateAt() { return updateAt; }
}
