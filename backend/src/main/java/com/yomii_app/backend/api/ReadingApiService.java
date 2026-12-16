package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.ReadingDtos.*;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.ChapterPageRepository;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.StoryRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// App chỉ thấy truyện và chương đã đăng, chưa bị xóa
@Service
@Transactional(readOnly = true)
public class ReadingApiService {
    private final StoryRepository stories;
    private final ChapterRepository chapters;
    private final ChapterPageRepository pages;
    private final CategoryRepository categories;

    public ReadingApiService(StoryRepository stories, ChapterRepository chapters,
                             ChapterPageRepository pages, CategoryRepository categories) {
        this.stories = stories;
        this.chapters = chapters;
        this.pages = pages;
        this.categories = categories;
    }

    public List<CategoryItem> categories() {
        return categories.findByDeletedAtIsNullAndStatusTrueOrderByNameAsc().stream().map(this::item).toList();
    }

    public StoryPage stories(String keyword, Long categoryId, String type, Boolean hasChapters,
                             String status, String sort, int page, int size) {
        Specification<Story> spec = (story, query, builder) -> {
            var conditions = new ArrayList<Predicate>();
            conditions.add(builder.isNull(story.get("deletedAt")));
            conditions.add(builder.isTrue(story.get("isPublished")));
            if (!keyword.isBlank()) {
                conditions.add(builder.like(builder.lower(story.get("title")),
                        "%" + keyword.strip().toLowerCase(Locale.ROOT) + "%"));
            }
            if (categoryId != null) {
                conditions.add(builder.equal(story.join("categories").get("id"), categoryId));
            }
            if ("NOVEL".equalsIgnoreCase(type)) {
                conditions.add(builder.equal(story.get("type"), "NOVEL"));
            } else if ("COMIC".equalsIgnoreCase(type)) {
                conditions.add(builder.or(builder.isNull(story.get("type")), builder.equal(story.get("type"), "COMIC")));
            }
            if (hasChapters != null) {
                conditions.add(builder.equal(story.get("hasChapters"), hasChapters));
            }
            if (!status.isBlank()) {
                conditions.add(builder.equal(story.get("status"), status));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
        Sort order = Sort.by("id").descending();
        if ("views".equals(sort)) {
            order = Sort.by("viewCount").descending().and(order);
        }
        var result = stories.findAll(spec,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50), order));
        return new StoryPage(result.getContent().stream().map(this::item).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    public StoryDetail story(Long id) {
        Story story = visibleStory(id);
        return new StoryDetail(item(story), story.getDescription(), visibleChapters(id).size());
    }

    public List<ChapterItem> chapters(Long storyId) {
        visibleStory(storyId);
        return visibleChapters(storyId).stream()
                .map(c -> new ChapterItem(c.getId(), c.getChapterNumber(), c.getTitle(), c.getCreateAt()))
                .toList();
    }

    @Transactional
    public ChapterContent read(Long chapterId) {
        Chapter chapter = chapters.findById(chapterId)
                .filter(this::visible)
                .orElseThrow(() -> notFound("Không tìm thấy chương."));
        Story story = visibleStory(chapter.getStory().getId());
        List<Long> order = visibleChapters(story.getId()).stream().map(Chapter::getId).toList();
        int index = order.indexOf(chapter.getId());
        boolean novel = "NOVEL".equals(story.getType());
        List<PageImage> images = novel ? List.of()
                : pages.findByChapter_IdAndDeletedAtIsNullOrderByPageNumberAsc(chapterId).stream()
                .map(p -> new PageImage(p.getPageNumber(), absolute(p.getImageUrl())))
                .toList();
        var content = new ChapterContent(chapter.getId(), story.getId(), story.getType(),
                chapter.getChapterNumber(), chapter.getTitle(), novel ? chapter.getContent() : null, images,
                index > 0 ? order.get(index - 1) : null,
                index >= 0 && index < order.size() - 1 ? order.get(index + 1) : null);
        stories.increaseViewCount(story.getId());
        return content;
    }

    private Story visibleStory(Long id) {
        return stories.findById(id)
                .filter(s -> s.getDeletedAt() == null && Boolean.TRUE.equals(s.getPublished()))
                .orElseThrow(() -> notFound("Không tìm thấy truyện."));
    }

    private boolean visible(Chapter chapter) {
        return chapter.getDeletedAt() == null && Boolean.TRUE.equals(chapter.getPublished())
                && chapter.getStory() != null;
    }

    private List<Chapter> visibleChapters(Long storyId) {
        return chapters.findByStory_IdAndDeletedAtIsNullOrderByChapterNumberAsc(storyId).stream()
                .filter(this::visible).toList();
    }

    private CategoryItem item(Category category) {
        return new CategoryItem(category.getId(), category.getName(), category.getSlug(), category.getDescription());
    }

    private StoryItem item(Story story) {
        var active = story.getCategories().stream()
                .filter(c -> c.getDeletedAt() == null && Boolean.TRUE.equals(c.getStatus()))
                .map(this::item).toList();
        return new StoryItem(story.getId(), story.getTitle(), story.getSlug(), story.getAuthorName(),
                story.getType(), story.getHasChapters(), absolute(story.getCoverImage()), story.getStatus(),
                story.getViewCount() == null ? 0 : story.getViewCount(), active, story.getUpdateAt());
    }

    // Trả địa chỉ đầy đủ để app tải ảnh trực tiếp
    private String absolute(String url) {
        if (url == null || url.isBlank()) return null;
        if (!url.startsWith("/")) return url;
        return ServletUriComponentsBuilder.fromCurrentContextPath().path(url).build().toUriString();
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
