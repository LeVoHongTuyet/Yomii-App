package com.yomii_app.backend.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

public final class ReadingDtos {
    private ReadingDtos() {}

    public record CategoryItem(Long id, String name, String slug, String description) {}

    public record StoryItem(Long id, String title, String slug, String authorName, String type,
                            boolean hasChapters, String coverImage, String status, long viewCount,
                            List<CategoryItem> categories, LocalDateTime updatedAt,
                            // Truyện do người đọc tự đăng (tác giả Yomii), không phải admin đăng
                            boolean byWriter) {}

    public record StoryDetail(StoryItem story, String description, int chapterCount) {}

    public record StoryPage(List<StoryItem> items, int page, int size, long totalItems, int totalPages,
                            @JsonInclude(JsonInclude.Include.NON_NULL) String snapshot) {}

    public record StoryUpdate(StoryItem story, Long chapterNumber, java.time.OffsetDateTime updatedAt) {}
    public record UpdatePage(List<StoryUpdate> items, int page, int size, long totalItems, int totalPages,
                             @JsonInclude(JsonInclude.Include.NON_NULL) String snapshot) {}

    // price, freeAt: chương đọc sớm (TT3). locked = người đang xem chưa mở được, phải trả xu hoặc chờ freeAt
    public record ChapterItem(Long id, Long number, String title, LocalDateTime createdAt,
                              Integer price, LocalDateTime freeAt, boolean locked) {}

    public record ChapterRow(Long id, Long number, String title, LocalDateTime createdAt,
                             Boolean earlyAccess, Integer coinPrice, LocalDateTime freeAt) {}

    public record PageImage(Integer number, String imageUrl, Integer width, Integer height) {}

    // locked: chưa mở chương đọc sớm, server không gửi nội dung (content null, pages trống)
    public record ChapterContent(Long id, Long storyId, String type, Long number, String title, String content,
                                 List<PageImage> pages, Long previousChapterId, Long nextChapterId,
                                 boolean locked, Integer price, LocalDateTime freeAt) {}
}
