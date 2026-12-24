package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.ReadingDtos.*;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.ChapterPageRepository;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.StoryTitleSearch;
import com.yomii_app.backend.service.FileUploadService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

// App chỉ thấy truyện và chương đã đăng, chưa bị xóa
@Service
@Transactional(readOnly = true)
public class ReadingApiService {
    private final StoryRepository stories;
    private final ChapterRepository chapters;
    private final ChapterPageRepository pages;
    private final CategoryRepository categories;
    private final FileUploadService files;
    private final StoryViewWindow viewWindow = new StoryViewWindow();
    private final StoryBrowseSnapshots browseSnapshots = new StoryBrowseSnapshots();

    public ReadingApiService(StoryRepository stories, ChapterRepository chapters,
                             ChapterPageRepository pages, CategoryRepository categories, FileUploadService files) {
        this.stories = stories;
        this.chapters = chapters;
        this.pages = pages;
        this.categories = categories;
        this.files = files;
    }

    public List<CategoryItem> categories() {
        return categories.findByDeletedAtIsNullAndStatusTrueOrderByNameAsc().stream().map(this::item).toList();
    }

    private record StoryFilters(String keyword, Long categoryId, String type, Boolean hasChapters,
                                String status, String sort, int size) {}
    private record UpdateFilters(String type, int size) {}

    public StoryPage stories(String keyword, Long categoryId, String type, Boolean hasChapters,
                             String status, String sort, int page, int size, String snapshot) {
        Specification<Story> spec = (story, query, builder) -> {
            var conditions = new ArrayList<Predicate>();
            conditions.add(builder.isNull(story.get("deletedAt")));
            conditions.add(builder.isTrue(story.get("isPublished")));
            if (!keyword.isBlank()) {
                conditions.add(StoryTitleSearch.contains(builder, story.get("title"), keyword));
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
        Sort byId = Sort.by("id").descending();
        Sort order = "views".equals(sort) ? Sort.by("viewCount").descending().and(byId) : byId;
        var paging = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50), order);
        if (snapshot != null) {
            var filters = new StoryFilters(keyword, categoryId, type, hasChapters, status, sort, paging.getPageSize());
            if ("new".equals(snapshot)) {
                var builder = entities.getCriteriaBuilder();
                var query = builder.createQuery(Long.class);
                var story = query.from(Story.class);
                var byStoryId = builder.desc(story.get("id"));
                query.select(story.get("id")).where(spec.toPredicate(story, query, builder));
                if ("views".equals(sort)) query.orderBy(builder.desc(story.get("viewCount")), byStoryId);
                else query.orderBy(byStoryId);
                snapshot = browseSnapshots.save(filters, entities.createQuery(query)
                        .setMaxResults(StoryBrowseSnapshots.MAX_IDS + 1).getResultList());
            }
            var slice = browseSnapshots.page(snapshot, filters, paging.getOffset(), paging.getPageSize());
            List<Story> pageStories = slice.ids().isEmpty() ? List.of()
                    : inOrder(slice.ids(), stories.findAll(spec.and((story, query, builder) ->
                            story.get("id").in(slice.ids()))), Story::getId);
            loadStoryCategories(pageStories.stream().map(Story::getId).toList());
            return new StoryPage(pageStories.stream().map(this::item).toList(), paging.getPageNumber(),
                    paging.getPageSize(), slice.total(), pageCount(slice.total(), paging.getPageSize()), snapshot);
        }
        var result = stories.findAll(spec, paging);
        loadStoryCategories(result.getContent().stream().map(Story::getId).toList());
        return new StoryPage(result.getContent().stream().map(this::item).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages(), null);
    }

    public record UpdateRow(Story story, Long number, java.time.LocalDateTime updated) {}

    public UpdatePage updates(String type, int page, int size, String snapshot) {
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
        String order = " order by c.updateAt desc, c.id desc";
        String projection = "select s, c.chapterNumber, c.updateAt ";
        long total;
        List<UpdateRow> rows;
        if (snapshot != null) {
            var filters = new UpdateFilters(kind, paging.getPageSize());
            if ("new".equals(snapshot)) {
                var ids = entities.createQuery("select s.id " + filter + latest + order, Long.class)
                        .setParameter("type", kind).setMaxResults(StoryBrowseSnapshots.MAX_IDS + 1).getResultList();
                snapshot = browseSnapshots.save(filters, ids);
            }
            var slice = browseSnapshots.page(snapshot, filters, paging.getOffset(), paging.getPageSize());
            total = slice.total();
            rows = slice.ids().isEmpty() ? List.of() : inOrder(slice.ids(),
                    entities.createQuery(projection + filter + latest + " and s.id in :ids", UpdateRow.class)
                            .setParameter("type", kind).setParameter("ids", slice.ids()).getResultList(),
                    row -> row.story().getId());
        } else {
            total = entities.createQuery("select count(distinct s.id) " + filter, Long.class)
                    .setParameter("type", kind).getSingleResult();
            rows = entities.createQuery(projection + filter + latest + order, UpdateRow.class)
                    .setParameter("type", kind).setFirstResult((int) Math.min(Integer.MAX_VALUE, paging.getOffset()))
                    .setMaxResults(paging.getPageSize()).getResultList();
        }
        loadStoryCategories(rows.stream().map(row -> row.story().getId()).toList());
        var items = rows.stream().map(row -> new StoryUpdate(item(row.story()), row.number(),
                row.updated().atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime())).toList();
        return new UpdatePage(items, paging.getPageNumber(), paging.getPageSize(), total,
                pageCount(total, paging.getPageSize()), snapshot);
    }

    private static int pageCount(long total, int size) {
        return (int) Math.ceil((double) total / size);
    }

    private static <T> List<T> inOrder(List<Long> ids, List<T> rows, Function<T, Long> idOf) {
        var byId = new HashMap<Long, T>();
        rows.forEach(row -> byId.put(idOf.apply(row), row));
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    // Nạp thể loại sau khi phân trang để truy vấn danh sách vẫn phân trang trong DB.
    private void loadStoryCategories(List<Long> storyIds) {
        if (storyIds.isEmpty()) return;
        entities.createQuery("select s from Story s left join fetch s.categories where s.id in :ids", Story.class)
                .setParameter("ids", storyIds).getResultList();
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
        return new StoryDetail(item(story), story.getDescription(),
                Math.toIntExact(chapters.countByStory_IdAndDeletedAtIsNullAndIsPublishedTrue(id)));
    }

    public List<ChapterItem> chapters(Long storyId) {
        return chapters(storyId, null);
    }

    // viewerId: người đang xem; chương đọc sớm họ đã mở thì không còn khóa (TT3)
    public List<ChapterItem> chapters(Long storyId, String viewerId) {
        visibleStory(storyId);
        var rows = chapters.findPublishedChapterItems(storyId);
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        java.util.Set<Long> opened = viewerId == null ? java.util.Set.of() : unlockedChapterIds(viewerId, storyId);
        return rows.stream().map(r -> {
            boolean paid = com.yomii_app.backend.entity.Chapter.paidNow(r.number(), r.earlyAccess(), r.freeAt(), now);
            return new ChapterItem(r.id(), r.number(), r.title(), r.createdAt(),
                    paid ? com.yomii_app.backend.entity.Chapter.UNLOCK_PRICE : null, paid ? r.freeAt() : null, paid && !opened.contains(r.id()));
        }).toList();
    }

    private java.util.Set<Long> unlockedChapterIds(String viewerId, Long storyId) {
        return new java.util.HashSet<>(entities.createQuery("""
                select u.chapter.id from ChapterUnlock u where u.user.id = :user and u.chapter.story.id = :story
                """, Long.class).setParameter("user", viewerId).setParameter("story", storyId).getResultList());
    }

    public boolean unlocked(String viewerId, Long chapterId) {
        return viewerId != null && !entities.createQuery(
                        "select u.id from ChapterUnlock u where u.user.id = :user and u.chapter.id = :chapter", Long.class)
                .setParameter("user", viewerId).setParameter("chapter", chapterId).setMaxResults(1).getResultList().isEmpty();
    }

    // Chương người đọc thấy được (đã đăng, truyện còn hiện)
    public Chapter visibleChapter(Long chapterId) {
        Chapter chapter = chapters.findById(chapterId)
                .filter(this::visible)
                .orElseThrow(() -> notFound("Không tìm thấy chương."));
        visibleStory(chapter.getStory().getId());
        return chapter;
    }

    public ChapterContent read(Long chapterId) {
        return read(chapterId, null);
    }

    // Chương đọc sớm chưa mở: không gửi nội dung, chỉ gửi giá và ngày mở miễn phí (TT3)
    public ChapterContent read(Long chapterId, String viewerId) {
        Chapter chapter = chapters.findById(chapterId)
                .filter(this::visible)
                .orElseThrow(() -> notFound("Không tìm thấy chương."));
        Story story = visibleStory(chapter.getStory().getId());
        List<Long> order = chapters.findPublishedChapterIds(story.getId());
        int index = order.indexOf(chapter.getId());
        boolean novel = "NOVEL".equals(story.getType());
        boolean paid = chapter.isPaidNow();
        boolean locked = paid && !unlocked(viewerId, chapterId);
        List<PageImage> images = novel || locked ? List.of()
                : pages.findByChapter_IdAndDeletedAtIsNullOrderByPageNumberAsc(chapterId).stream()
                .map(this::pageImage)
                .toList();
        return new ChapterContent(chapter.getId(), story.getId(), story.getType(),
                chapter.getChapterNumber(), chapter.getTitle(), novel && !locked ? chapter.getContent() : null, images,
                index > 0 ? order.get(index - 1) : null,
                index >= 0 && index < order.size() - 1 ? order.get(index + 1) : null,
                locked, paid ? com.yomii_app.backend.entity.Chapter.UNLOCK_PRICE : null, paid ? chapter.getFreeAt() : null);
    }

    private PageImage pageImage(ChapterPage page) {
        var dimensions = files.chapterPageDimensions(page.getImageUrl());
        return new PageImage(page.getPageNumber(), absolute(page.getImageUrl()),
                dimensions == null ? null : dimensions.width(), dimensions == null ? null : dimensions.height());
    }

    @Transactional
    public void recordView(Long chapterId, String readerId) {
        Long storyId = chapters.findPublicStoryIdForChapter(chapterId)
                .orElseThrow(() -> notFound("Không tìm thấy chương."));
        var key = new StoryViewWindow.Key(readerId, storyId);
        Long reservedAt = viewWindow.reserve(key);
        if (reservedAt == null) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) viewWindow.release(key, reservedAt);
            }
        });
        stories.increaseViewCount(storyId);
        stories.addDailyView(storyId, java.time.LocalDate.now());
    }

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entities;

    // name: họ tên người viết (trống thì dùng username). avatar: địa chỉ đầy đủ hoặc null.
    // hidden = bình luận đã bị admin ẩn; chỉ người viết thấy (GA4)
    public record ReaderComment(Long id, String username, String name, String avatar, String content,
                                java.time.LocalDateTime createdAt, boolean hidden) {}

    public ReaderComment readerComment(com.yomii_app.backend.entity.Comment comment) {
        var user = comment.getUser();
        return readerComment(comment.getId(), user.getUsername(), user.getLastName(), user.getFirstName(),
                user.getAvatarImage(), comment.getContent(), comment.getCreateAt(), !Boolean.TRUE.equals(comment.getStatus()));
    }

    private ReaderComment readerComment(Long id, String username, String lastName, String firstName, String avatar,
                                        String content, java.time.LocalDateTime createdAt, boolean hidden) {
        String name = java.util.stream.Stream.of(lastName, firstName)
                .filter(part -> part != null && !part.isBlank()).map(String::strip)
                .collect(java.util.stream.Collectors.joining(" "));
        return new ReaderComment(id, username, name.isEmpty() ? username : name, absolute(avatar), content, createdAt, hidden);
    }

    // Mới nhất trước, chia trang để app tải thêm. size giới hạn 1–50.
    public List<ReaderComment> recentComments(Long id, int page, int size) {
        return recentComments(id, page, size, null);
    }

    // viewerId: người đang xem; bình luận bị ẩn của chính họ vẫn hiện kèm hidden = true (GA4)
    public List<ReaderComment> recentComments(Long id, int page, int size, String viewerId) {
        visibleStory(id);
        int limit = Math.clamp(size, 1, 50);
        int first = (int) Math.min((long) Math.max(page, 0) * limit, Integer.MAX_VALUE);
        return entities.createQuery("""
                select c.id, u.username, u.lastName, u.firstName, u.avatarImage, c.content, c.createAt, c.status
                from Comment c join c.user u
                where c.story.id = :id and c.deletedAt is null and u.deletedAt is null
                  and (c.status = true or u.id = :viewer)
                order by c.createAt desc, c.id desc
                """, Object[].class).setParameter("id", id).setParameter("viewer", viewerId == null ? "" : viewerId)
                .setFirstResult(first).setMaxResults(limit).getResultList().stream()
                .map(r -> readerComment((Long) r[0], (String) r[1], (String) r[2], (String) r[3], (String) r[4],
                        (String) r[5], (java.time.LocalDateTime) r[6], !Boolean.TRUE.equals(r[7])))
                .toList();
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

    private CategoryItem item(Category category) {
        return new CategoryItem(category.getId(), category.getName(), category.getSlug(), category.getDescription());
    }

    public StoryItem storyItem(Story story) {
        return item(story);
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
    public String absoluteUrl(String url) {
        return absolute(url);
    }

    private String absolute(String url) {
        if (url == null || url.isBlank()) return null;
        if (!url.startsWith("/")) return url;
        return ServletUriComponentsBuilder.fromCurrentContextPath().path(url).build().toUriString();
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
