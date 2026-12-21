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

    public record UpdateRow(Story story, Long number, java.time.LocalDateTime updated) {}

    public UpdatePage updates(String type, int page, int size) {
        var paging = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        // Không tải nội dung chương. Nếu cùng thời điểm, ưu tiên chương có ID lớn hơn.
        String filter = """
                from Chapter c join c.story s
                where s.deletedAt is null and s.isPublished = true
                  and c.deletedAt is null and c.isPublished = true
                  and (:type = '' or coalesce(s.type, 'COMIC') = :type)
                """;
        String latest = """
                  and not exists (select n.id from Chapter n where n.story = s
                    and n.deletedAt is null and n.isPublished = true
                    and (n.updateAt > c.updateAt or (n.updateAt = c.updateAt and n.id > c.id)))
                """;
        String kind = type.toUpperCase(Locale.ROOT);
        long total = entities.createQuery("select count(distinct s.id) " + filter, Long.class)
                .setParameter("type", kind).getSingleResult();
        var rows = entities.createQuery("select s, c.chapterNumber, c.updateAt " + filter + latest
                        + " order by c.updateAt desc, c.id desc", UpdateRow.class)
                .setParameter("type", kind).setFirstResult((int) Math.min(Integer.MAX_VALUE, paging.getOffset()))
                .setMaxResults(paging.getPageSize()).getResultList();
        // Nạp thể loại cho cả trang sau khi phân trang, tránh một truy vấn mỗi truyện.
        if (!rows.isEmpty()) {
            entities.createQuery("select s from Story s left join fetch s.categories where s.id in :ids", Story.class)
                    .setParameter("ids", rows.stream().map(row -> row.story().getId()).toList()).getResultList();
        }
        var items = rows.stream().map(row -> new StoryUpdate(item(row.story()), row.number(),
                row.updated().atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime())).toList();
        return new UpdatePage(items, paging.getPageNumber(), paging.getPageSize(), total,
                (int) Math.ceil((double) total / paging.getPageSize()));
    }

    public record LibraryBook(Long id, String title, String authorName, String type,
                              String coverImage, List<Long> chapterIds) {}
    public record ChapterKey(Long storyId, Long chapterId) {}

    public List<LibraryBook> library(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        if (ids.size() > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tối đa 50 truyện mỗi lần.");
        }
        var books = entities.createQuery("""
                select s from Story s where s.id in :ids and s.deletedAt is null and s.isPublished = true
                """, Story.class).setParameter("ids", ids).getResultList();
        // Chỉ cần thứ tự các chương công khai, không tải nội dung truyện chữ.
        var order = entities.createQuery("""
                select c.story.id, c.id from Chapter c where c.story.id in :ids
                and c.deletedAt is null and c.isPublished = true
                order by c.story.id, c.chapterNumber, c.id
                """, ChapterKey.class).setParameter("ids", ids).getResultList().stream()
                .collect(java.util.stream.Collectors.groupingBy(ChapterKey::storyId,
                        java.util.stream.Collectors.mapping(ChapterKey::chapterId, java.util.stream.Collectors.toList())));
        return books.stream().map(s -> new LibraryBook(s.getId(), s.getTitle(), s.getAuthorName(),
                s.getType(), absolute(s.getCoverImage()), order.getOrDefault(s.getId(), List.of()))).toList();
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

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entities;

    public record ReaderComment(Long id, String username, String content) {}

    public List<ReaderComment> recentComments(Long id) {
        visibleStory(id);
        return entities.createQuery("""
                select c.id, u.username, c.content from Comment c join c.user u
                where c.story.id = :id and c.deletedAt is null and c.status = true and u.deletedAt is null
                order by c.createAt desc, c.id desc
                """, ReaderComment.class).setParameter("id", id).setMaxResults(5).getResultList();
    }

    public Story visibleStory(Long id) {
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
