package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// GM25: một truyện trong danh sách đọc
@Entity
@Table(name = "reading_list_item", uniqueConstraints = @UniqueConstraint(name = "uk_reading_list_story", columnNames = {"list_id", "story_id"}),
        indexes = @Index(name = "idx_reading_list_item_story", columnList = "story_id"))
public class ReadingListItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "list_id", nullable = false)
    private ReadingList list;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_id", nullable = false)
    private Story story;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime addedAt;

    public ReadingListItem() {}

    public ReadingListItem(ReadingList list, Story story) {
        this.list = list;
        this.story = story;
    }

    public Long getId() { return id; }
    public ReadingList getList() { return list; }
    public Story getStory() { return story; }
    public LocalDateTime getAddedAt() { return addedAt; }
}
