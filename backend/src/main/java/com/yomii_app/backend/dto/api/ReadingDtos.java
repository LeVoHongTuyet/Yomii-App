package com.yomii_app.backend.dto.api;

import java.time.LocalDateTime;
import java.util.List;

public final class ReadingDtos {
    private ReadingDtos() {}

    public record CategoryItem(Long id, String name, String slug, String description) {}

    public record StoryItem(Long id, String title, String slug, String authorName, String type,
                            boolean hasChapters, String coverImage, String status, long viewCount,
                            List<CategoryItem> categories, LocalDateTime updatedAt) {}

    public record StoryDetail(StoryItem story, String description, int chapterCount) {}

    public record StoryPage(List<StoryItem> items, int page, int size, long totalItems, int totalPages) {}

    public record StoryUpdate(StoryItem story, Long chapterNumber, java.time.OffsetDateTime updatedAt) {}
    public record UpdatePage(List<StoryUpdate> items, int page, int size, long totalItems, int totalPages) {}

    public record ChapterItem(Long id, Long number, String title, LocalDateTime createdAt) {}

    public record PageImage(Integer number, String imageUrl) {}

    public record ChapterContent(Long id, Long storyId, String type, Long number, String title, String content,
                                 List<PageImage> pages, Long previousChapterId, Long nextChapterId) {}
}
