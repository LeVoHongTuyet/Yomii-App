package com.yomii_app.backend.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

public final class ReadingDtos {
    private ReadingDtos() {}

    // storyCount: số truyện đang hiện của thể loại, chỉ có trong danh sách thể loại (không có khi nằm trong truyện)
    public record CategoryItem(Long id, String name, String slug, String description,
                               @JsonInclude(JsonInclude.Include.NON_NULL) Long storyCount) {}

    public record StoryItem(Long id, String title, String slug, String authorName, String type,
                            boolean hasChapters, String coverImage, String status, long viewCount,
                            List<CategoryItem> categories, LocalDateTime updatedAt,
                            @JsonInclude(JsonInclude.Include.NON_NULL) String summary) {}

    public record StoryDetail(StoryItem story, String description, int chapterCount) {}

    public record StoryPage(List<StoryItem> items, int page, int size, long totalItems, int totalPages,
                            @JsonInclude(JsonInclude.Include.NON_NULL) String snapshot) {}

    public record StoryUpdate(StoryItem story, Long chapterNumber, java.time.OffsetDateTime updatedAt) {}
    public record UpdatePage(List<StoryUpdate> items, int page, int size, long totalItems, int totalPages,
                             @JsonInclude(JsonInclude.Include.NON_NULL) String snapshot) {}

    public record ChapterItem(Long id, Long number, String title, LocalDateTime createdAt) {}

    public record PageImage(Integer number, String imageUrl, Integer width, Integer height) {}

    public record ChapterContent(Long id, Long storyId, String type, Long number, String title, String content,
                                 List<PageImage> pages, Long previousChapterId, Long nextChapterId) {}
}
