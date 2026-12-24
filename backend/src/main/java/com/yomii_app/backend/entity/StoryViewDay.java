package com.yomii_app.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDate;

// Số lượt xem của một truyện trong một ngày, để xếp hạng theo ngày, tuần, tháng (GM3)
@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_story_view_day", columnNames = {"story_id", "view_day"}))
public class StoryViewDay {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "story_id")
    private Story story;

    @Column(name = "view_day", nullable = false)
    private LocalDate day;

    @Column(nullable = false)
    private Long views;

    public Long getId() { return id; }
    public Story getStory() { return story; }
    public LocalDate getDay() { return day; }
    public Long getViews() { return views; }
}
