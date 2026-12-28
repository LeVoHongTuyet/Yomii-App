package com.yomii_app.backend.service;

import com.yomii_app.backend.exception.ResourceNotFoundException;

import com.yomii_app.backend.dto.request.StoryCreationRequest;
import com.yomii_app.backend.dto.request.StoryUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.repository.ChapterPageRepository;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.StoryTitleSearch;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.FavoriteRepository;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import java.text.Normalizer;
import java.util.Objects;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;
import java.util.LinkedHashSet;

@Service
public class StoryService {
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    @Autowired
    private StoryRepository storyRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ChapterRepository chapterRepository;

    @Autowired
    private ChapterPageRepository chapterPageRepository;

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private com.yomii_app.backend.community.AuthorService authorService;

    @Autowired
    private ReadingHistoryRepository readingHistoryRepository;

    @Autowired
    private FileUploadService fileUploadService;

    public List<Category> getSelectableCategories() {
        return categoryRepository.findByDeletedAtIsNullAndStatusTrueOrderByNameAsc();
    }

    public Set<Category> validateCategories(Set<Long> categoryIds, Set<Long> existingIds) {
        if (categoryIds == null || categoryIds.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất một thể loại.");
        }
        if (categoryIds.stream().anyMatch(id -> id == null || id < 1)) {
            throw new IllegalArgumentException("Thể loại đã chọn không hợp lệ.");
        }
        List<Category> categories = categoryRepository.findAllById(categoryIds);
        if (categories.size() != categoryIds.size()) {
            throw new IllegalArgumentException("Không tìm thấy thể loại đã chọn. Vui lòng chọn lại.");
        }
        for (Category category : categories) {
            if ((category.getDeletedAt() != null || !Boolean.TRUE.equals(category.getStatus()))
                    && !existingIds.contains(category.getId())) {
                throw new IllegalArgumentException("Vui lòng chọn thể loại đang hoạt động và chưa bị xóa.");
            }
        }
        return new LinkedHashSet<>(categories);
    }

    @Transactional
    public Story createStory(StoryCreationRequest request){
        validateStory(request.getTitle(), request.getAuthorName(), request.getDescription(),
                request.getStatus(), request.getPublished(), request.getViewCount());
        validateStoryFormat(request.getType(), request.getHasChapters(), request.getContent(), request.getPublished());
        Story story = new Story();
        story.setCategories(validateCategories(request.getCategoryIds(), Set.of()));

        story.setType(request.getType());
        story.setHasChapters(request.getHasChapters());
        story.setContent(null);
        story.setTitle(request.getTitle().strip());
        story.setDescription(request.getDescription());
        story.setSlug(uniqueSlug(request.getTitle().strip(), null));
        story.setStatus(request.getStatus());
        story.setAuthorName(request.getAuthorName() == null ? null : request.getAuthorName().strip());
        story.setCoverImage(request.getCoverImage());
        story.setPublished(request.getPublished());
        story.setViewCount(request.getViewCount() == null ? 0L : request.getViewCount());
        story.setAuthorNotified(false);

        Story saved = storyRepository.save(story);
        if (!request.getHasChapters()) {
            createSingleChapter(saved, request.getContent());
        }
        if (authorService != null) authorService.storyPublished(saved);
        return saved;
    }
    // Kiểm tra dữ liệu form trước khi lưu hoặc tải ảnh lên
    public void validateStory(String title, String authorName, String description,
                              String status, Boolean published, Long viewCount) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Tên truyện không được để trống hoặc chỉ có khoảng trắng.");
        }
        if (title.length() > 200) {
            throw new IllegalArgumentException("Tên truyện tối đa 200 ký tự.");
        }
        if (authorName != null && authorName.length() > 150) {
            throw new IllegalArgumentException("Tên tác giả tối đa 150 ký tự.");
        }
        if (description != null && description.length() > 255) {
            throw new IllegalArgumentException("Mô tả tối đa 255 ký tự.");
        }
        if (!"Đang cập nhật".equals(status) && !"Hoàn thành".equals(status)) {
            throw new IllegalArgumentException("Vui lòng chọn trạng thái Đang cập nhật hoặc Hoàn thành.");
        }
        if (published == null) {
            throw new IllegalArgumentException("Vui lòng chọn Đã đăng hoặc Bản nháp.");
        }
        if (viewCount != null && viewCount < 0) {
            throw new IllegalArgumentException("Lượt xem phải là số nguyên từ 0 trở lên.");
        }
    }

    public void validateStoryFormat(String type, Boolean hasChapters, String content, Boolean published) {
        if (!"COMIC".equals(type) && !"NOVEL".equals(type)) {
            throw new IllegalArgumentException("Vui lòng chọn Truyện tranh hoặc Truyện chữ.");
        }
        if (hasChapters == null) {
            throw new IllegalArgumentException("Vui lòng chọn cách chia chương hợp lệ.");
        }
    }

    public void validateStoryFormatChange(Long storyId, String type, Boolean hasChapters) {
        Story story = getStory(storyId);
        if ((!story.getType().equals(type) || !story.getHasChapters().equals(hasChapters))
                && ((story.getContent() != null && !story.getContent().isBlank())
                || (chapterRepository.existsByStory_Id(storyId) && !hasOnlyEmptySingleChapter(story)))) {
            throw new IllegalArgumentException("Truyện đã có nội dung hoặc chương (kể cả trong thùng rác), không thể đổi loại hoặc cách chia chương.");
        }
    }

    private String toSlug(String name) {
        String slug = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replace('đ', 'd')
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        // Tên không có chữ Latin hay số (vd. "ヨミ物語") thì dùng "truyen", uniqueSlug thêm -2, -3... (Q8)
        return slug.isEmpty() ? "truyen" : slug;
    }



    //pagination: 10 truyện/trang, sắp xếp ID giảm dần để thứ tự ổn định.
    @Transactional(readOnly = true)
    public Page<Story> getStoryPage(String keyword, int page) {
        var pageable = PageRequest.of(Math.max(0, page), 10, Sort.by("id").descending());
        Page<Story> result = keyword == null || keyword.isBlank()
                ? storyRepository.findByDeletedAtIsNull(pageable)
                : storyRepository.findByDeletedAtIsNullAndTitleContainingIgnoreCase(keyword.strip(), pageable);
        if (result.getTotalPages() > 0 && page >= result.getTotalPages()) {
            return getStoryPage(keyword, result.getTotalPages() - 1);
        }
        result.getContent().forEach(story -> story.getCategories().size());
        return result;
    }

    //search: tìm theo một phần tên truyện, bỏ khoảng trắng ở hai đầu.
    public List<Story> searchStories(String keyword) {
        if (keyword == null || keyword.isBlank()) return getStories();
        return storyRepository.findByDeletedAtIsNullAndTitleContainingIgnoreCase(keyword.strip());
    }

    public List<Story> getStories(){
        return storyRepository.findByDeletedAtIsNull();
    }

    public Story getStory(Long id){
        return storyRepository.findById(id).orElseThrow(()->new ResourceNotFoundException("Không tìm thấy truyện đã chọn."));
    }

    @Transactional
    public Story updateStory(Long storyId, StoryUpdateRequest request){
        validateStory(request.getTitle(), request.getAuthorName(), request.getDescription(),
                request.getStatus(), request.getPublished(), request.getViewCount());
        Story story = getStory(storyId);
        // Form không gửi nội dung thì giữ nội dung đang có ở trang đọc
        Chapter single = Boolean.FALSE.equals(story.getHasChapters()) ? findSingleChapter(storyId) : null;
        String content = request.getContent() != null || single == null ? request.getContent() : single.getContent();
        validateStoryFormat(request.getType(), request.getHasChapters(), content, request.getPublished());
        validateStoryFormatChange(storyId, request.getType(), request.getHasChapters());
        if (single != null && request.getHasChapters()) {
            chapterRepository.delete(single);
        }
        Set<Category> categories = validateCategories(request.getCategoryIds(), story.getCategoryIds());
        // Tính slug trước khi sửa entity
        String slug = uniqueSlug(request.getTitle().strip(), storyId);
        story.getCategories().clear();
        story.getCategories().addAll(categories);

        story.setType(request.getType());
        story.setHasChapters(request.getHasChapters());
        story.setContent(null);
        story.setTitle(request.getTitle().strip());
        story.setDescription(request.getDescription());
        story.setSlug(slug);
        story.setPublished(request.getPublished());
        String oldCover = story.getCoverImage();
        story.setCoverImage(request.getCoverImage());
        story.setAuthorName(request.getAuthorName() == null ? null : request.getAuthorName().strip());
        if (request.getViewCount() != null) {
            story.setViewCount(request.getViewCount());
        }
        if(request.getStatus()!=null){
            story.setStatus(request.getStatus());
        }
        Story saved = storyRepository.save(story);
        syncSingleChapter(saved, content);
        if (authorService != null) authorService.storyPublished(saved);
        storyRepository.flush();
        if (oldCover != null && !oldCover.equals(saved.getCoverImage())) {
            deleteUnusedCoverAfterCommit(oldCover);
        }
        return saved;
    }


    // Giữ lại ảnh nếu còn truyện khác (kể cả trong thùng rác) đang dùng
    private void deleteUnusedCoverAfterCommit(String coverImage) {
        if (coverImage != null && coverImage.startsWith("/uploads/covers/")
                && storyRepository.countByCoverImage(coverImage) == 0) {
            fileUploadService.deleteImageAfterCommit(coverImage);
        }
    }

    // Chuyển truyện vào thùng rác, kéo theo chương, trang và dữ liệu của truyện
    @Transactional
    public void deleteStory(Long storyId){
        Story story = getStory(storyId);
        if (story.getDeletedAt() != null) {
            return;
        }
        LocalDateTime now = Trash.now();
        story.setDeletedAt(now);
        storyRepository.save(story);
        chapterRepository.saveAll(Trash.moveIn(chapterRepository.findByStory_Id(storyId),
                Chapter::getDeletedAt, Chapter::setDeletedAt, now));
        chapterPageRepository.saveAll(Trash.moveIn(chapterPageRepository.findByChapter_Story_Id(storyId),
                ChapterPage::getDeletedAt, ChapterPage::setDeletedAt, now));
        favoriteRepository.saveAll(Trash.moveIn(favoriteRepository.findByStory_Id(storyId),
                Favorite::getDeletedAt, Favorite::setDeletedAt, now));
        commentRepository.saveAll(Trash.moveIn(commentRepository.findByStory_Id(storyId),
                Comment::getDeletedAt, Comment::setDeletedAt, now));
        readingHistoryRepository.saveAll(Trash.moveIn(readingHistoryRepository.findByStory_Id(storyId),
                ReadingHistory::getDeletedAt, ReadingHistory::setDeletedAt, now));
    }

    public List<Story> getDeletedStories() {
        return storyRepository.findByDeletedAtIsNotNull();
    }

    // Số dữ liệu đi kèm truyện theo từng loại, dùng cho hộp xác nhận.
    // scope: "active" = sẽ vào thùng rác, "restore" = sẽ quay về khi khôi phục, "all" = sẽ mất khi xóa vĩnh viễn
    public Map<String, Long> countStoryData(Story story, String scope) {
        Long storyId = story.getId();
        Trash.Scope kind = switch (scope) {
            case "active" -> Trash.Scope.ACTIVE;
            case "restore" -> Trash.Scope.SAME_TIME;
            default -> Trash.Scope.ALL;
        };
        LocalDateTime time = story.getDeletedAt();
        Map<String, Long> counts = new LinkedHashMap<>();
        if (!Boolean.FALSE.equals(story.getHasChapters())) {
            putCount(counts, "Chương", Trash.count(kind,
                    () -> chapterRepository.countByStory_IdAndDeletedAtIsNull(storyId),
                    () -> time == null ? 0 : chapterRepository.countByStory_IdAndDeletedAt(storyId, time),
                    () -> chapterRepository.countByStory_Id(storyId)));
        }
        putCount(counts, "Trang ảnh", Trash.count(kind,
                () -> chapterPageRepository.countByChapter_Story_IdAndDeletedAtIsNull(storyId),
                () -> time == null ? 0 : chapterPageRepository.countByChapter_Story_IdAndDeletedAt(storyId, time),
                () -> chapterPageRepository.countByChapter_Story_Id(storyId)));
        putCount(counts, "Lượt yêu thích", Trash.count(kind,
                () -> favoriteRepository.countByStory_IdAndDeletedAtIsNull(storyId),
                () -> time == null ? 0 : favoriteRepository.countByStory_IdAndDeletedAt(storyId, time),
                () -> favoriteRepository.countByStory_Id(storyId)));
        putCount(counts, "Bình luận", Trash.count(kind,
                () -> commentRepository.countByStory_IdAndDeletedAtIsNull(storyId),
                () -> time == null ? 0 : commentRepository.countByStory_IdAndDeletedAt(storyId, time),
                () -> commentRepository.countByStory_Id(storyId)));
        putCount(counts, "Lịch sử đọc", Trash.count(kind,
                () -> readingHistoryRepository.countByStory_IdAndDeletedAtIsNull(storyId),
                () -> time == null ? 0 : readingHistoryRepository.countByStory_IdAndDeletedAt(storyId, time),
                () -> readingHistoryRepository.countByStory_Id(storyId)));
        return counts;
    }

    static void putCount(Map<String, Long> counts, String name, long count) {
        if (count > 0) {
            counts.put(name, count);
        }
    }

    // Xóa vĩnh viễn truyện cùng toàn bộ dữ liệu của nó, kể cả mục đã nằm sẵn trong thùng rác
    @Transactional
    public void deleteForceStory(Long storyId) {
        Story story = getStory(storyId);

        if (story.getDeletedAt() == null) {
            throw new IllegalStateException(
                    "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn"
            );
        }

        List<ChapterPage> pages = chapterPageRepository.findByChapter_Story_Id(storyId);
        readingHistoryRepository.deleteAll(readingHistoryRepository.findByStory_Id(storyId));
        favoriteRepository.deleteAll(favoriteRepository.findByStory_Id(storyId));
        // Báo cáo, đánh giá, lượt xem theo ngày chỉ thuộc truyện này (GM2–GM4)
        entityManager.createQuery("delete from Report r where r.story.id = :id").setParameter("id", storyId).executeUpdate();
        entityManager.createQuery("delete from Rating r where r.story.id = :id").setParameter("id", storyId).executeUpdate();
        entityManager.createQuery("delete from Banner b where b.story.id = :id").setParameter("id", storyId).executeUpdate();
        // GM25: gỡ truyện khỏi danh sách đọc của người dùng
        entityManager.createQuery("delete from ReadingListItem i where i.story.id = :id").setParameter("id", storyId).executeUpdate();
        // Thanh toán: lượt mở khóa đi theo chương; giao dịch giữ lại để đối soát
        entityManager.createQuery("delete from ChapterUnlock u where u.chapter.story.id = :id").setParameter("id", storyId).executeUpdate();
        entityManager.createQuery("update CoinTransaction t set t.chapter = null where t.chapter.id in (select c.id from Chapter c where c.story.id = :id)").setParameter("id", storyId).executeUpdate();
        entityManager.createQuery("update Announcement a set a.story = null where a.story.id = :id").setParameter("id", storyId).executeUpdate();
        storyRepository.deleteDailyViews(storyId);
        // Trả lời và lượt thích bình luận (GM15) xóa trước bình luận
        entityManager.createQuery("delete from CommentLike l where l.comment.id in (select c.id from Comment c where c.story.id = :id)").setParameter("id", storyId).executeUpdate();
        entityManager.createQuery("update Comment c set c.parent = null where c.story.id = :id").setParameter("id", storyId).executeUpdate();
        commentRepository.deleteAll(commentRepository.findByStory_Id(storyId));
        chapterPageRepository.deleteAll(pages);
        chapterRepository.deleteAll(chapterRepository.findByStory_Id(storyId));
        storyRepository.delete(story);
        storyRepository.flush();

        pages.stream().map(ChapterPage::getImageUrl).distinct().forEach(this::deleteUnusedPageImageAfterCommit);
        deleteUnusedCoverAfterCommit(story.getCoverImage());
    }

    // Giữ lại ảnh nếu còn trang khác đang dùng
    private void deleteUnusedPageImageAfterCommit(String imageUrl) {
        if (imageUrl != null && imageUrl.startsWith("/uploads/pages/")
                && chapterPageRepository.countByImageUrl(imageUrl) == 0) {
            fileUploadService.deleteImageAfterCommit(imageUrl);
        }
    }

    // Khôi phục truyện cùng những mục bị xóa cùng lúc với truyện
    @Transactional
    public void restoreStory(Long storyId) {
        Story story = getStory(storyId);
        LocalDateTime time = story.getDeletedAt();
        if (time == null) {
            return;
        }
        story.setDeletedAt(null);
        storyRepository.save(story);
        chapterRepository.saveAll(Trash.restore(chapterRepository.findByStory_Id(storyId),
                Chapter::getDeletedAt, Chapter::setDeletedAt, time));
        chapterPageRepository.saveAll(Trash.restore(chapterPageRepository.findByChapter_Story_Id(storyId),
                ChapterPage::getDeletedAt, ChapterPage::setDeletedAt, time));
        // Mục của người dùng còn trong thùng rác thì chờ người dùng được khôi phục (Q5)
        favoriteRepository.saveAll(Trash.restore(favoriteRepository.findByStory_Id(storyId),
                Favorite::getDeletedAt, Favorite::setDeletedAt, time, item -> userDeletedAt(item.getUser())));
        commentRepository.saveAll(Trash.restore(commentRepository.findByStory_Id(storyId),
                Comment::getDeletedAt, Comment::setDeletedAt, time, item -> userDeletedAt(item.getUser())));
        // Lịch sử của chương vẫn còn trong thùng rác (xóa riêng trước đó) thì chờ chương (Q13)
        readingHistoryRepository.saveAll(Trash.restore(readingHistoryRepository.findByStory_Id(storyId),
                ReadingHistory::getDeletedAt, ReadingHistory::setDeletedAt, time,
                item -> Trash.heldBy(userDeletedAt(item.getUser()),
                        item.getChapter() == null ? null : item.getChapter().getDeletedAt())));
    }

    private static LocalDateTime userDeletedAt(com.yomii_app.backend.entity.User user) {
        return user == null ? null : user.getDeletedAt();
    }

    // Truyện được phép trùng tên, nhưng slug phải khác nhau
    private String uniqueSlug(String title, Long excludedId) {
        String base = toSlug(title);
        String slug = base;
        for (int i = 2; storyRepository.findBySlug(slug).stream()
                .anyMatch(other -> !Objects.equals(other.getId(), excludedId)); i++) {
            slug = base + "-" + i;
        }
        return slug;
    }

    // Truyện 1 tập có đúng một chương để đọc, giống truyện nhiều chương
    public Chapter createSingleChapter(Story story, String content) {
        Chapter chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Toàn truyện");
        chapter.setChapterNumber(1L);
        chapter.setPublished(story.getPublished());
        chapter.setContent("NOVEL".equals(story.getType()) ? content : null);
        return chapterRepository.save(chapter);
    }

    private Chapter findSingleChapter(Long storyId) {
        return chapterRepository.findByStory_IdAndDeletedAtIsNullOrderByChapterNumberAsc(storyId)
                .stream().findFirst().orElse(null);
    }

    private void syncSingleChapter(Story story, String content) {
        if (story.getHasChapters()) {
            // Vừa đổi từ 1 tập (chưa có gì) sang nhiều chương thì bỏ chương trống
            return;
        }
        Chapter chapter = findSingleChapter(story.getId());
        if (chapter == null) {
            createSingleChapter(story, content);
            return;
        }
        chapter.setPublished(story.getPublished());
        chapter.setContent("NOVEL".equals(story.getType()) ? content : null);
        chapterRepository.save(chapter);
    }

    private boolean hasOnlyEmptySingleChapter(Story story) {
        if (story.getHasChapters()) {
            return false;
        }
        Chapter chapter = findSingleChapter(story.getId());
        return chapter != null && (chapter.getContent() == null || chapter.getContent().isBlank())
                && !chapterPageRepository.existsByChapter_Id(chapter.getId())
                && !readingHistoryRepository.existsByChapter_Id(chapter.getId());
    }

    // Lọc danh sách truyện theo tên, thể loại, loại, trạng thái và xuất bản
    @Transactional(readOnly = true)
    public Page<Story> filterStoryPage(String keyword, Long categoryId, String format,
                                       String status, Boolean published, int page) {
        org.springframework.data.jpa.domain.Specification<Story> spec = (story, query, builder) -> {
            var conditions = new ArrayList<jakarta.persistence.criteria.Predicate>();
            conditions.add(builder.isNull(story.get("deletedAt")));
            if (keyword != null && !keyword.isBlank()) {
                conditions.add(StoryTitleSearch.contains(builder, story.get("title"), keyword));
            }
            if (categoryId != null) {
                conditions.add(builder.equal(story.join("categories").get("id"), categoryId));
            }
            if ("comic".equals(format)) {
                conditions.add(builder.or(builder.isNull(story.get("type")), builder.equal(story.get("type"), "COMIC")));
            } else if ("novel".equals(format)) {
                conditions.add(builder.equal(story.get("type"), "NOVEL"));
            } else if ("short".equals(format)) {
                conditions.add(builder.equal(story.get("hasChapters"), false));
            }
            if (status != null && !status.isBlank()) {
                conditions.add(builder.equal(story.get("status"), status));
            }
            if (published != null) {
                conditions.add(builder.equal(story.get("isPublished"), published));
            }
            return builder.and(conditions.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        var pageable = PageRequest.of(Math.max(0, page), 10, Sort.by("id").descending());
        Page<Story> result = storyRepository.findAll(spec, pageable);
        if (result.getTotalPages() > 0 && page >= result.getTotalPages()) {
            return filterStoryPage(keyword, categoryId, format, status, published, result.getTotalPages() - 1);
        }
        result.getContent().forEach(story -> story.getCategories().size());
        return result;
    }
}
