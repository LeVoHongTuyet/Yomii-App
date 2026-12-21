package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "story_id"}))
public class LibraryVisit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Story story;

    private long viewedAt;

    protected LibraryVisit() {}

    public LibraryVisit(User user, Story story, long viewedAt) {
        this.user = user;
        this.story = story;
        this.viewedAt = viewedAt;
    }

    public long getViewedAt() { return viewedAt; }
    public void setViewedAt(long viewedAt) { this.viewedAt = viewedAt; }
}
