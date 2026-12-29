package com.yomii_app.backend.writer;

import com.yomii_app.backend.community.AuthorService;
import com.yomii_app.backend.community.CommentFilter;
import com.yomii_app.backend.community.NoticeService;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.service.FileUploadService;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.*;

// Người đọc tự đăng truyện chữ. Truyện và chương nào cũng phải được admin duyệt mới hiện (isPublished = true).
@Service
public class WriterService {
    public static final String DRAFT = "DRAFT";
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    static final int STORIES_PER_DAY = 3;
    static final int CHAPTERS_PER_DAY = 30;
    static final int MAX_DRAFT_STORIES = 20;
    static final int MIN_SUBMIT_CHARS = 300;
    static final int MAX_CHAPTER_CHARS = 100_000;
    // Truyện tranh: chương cần ít nhất 1 trang ảnh, tối đa 200 trang, mỗi lần tải tối đa 20 ảnh
    static final int MIN_COMIC_PAGES = 1;
    static final int MAX_COMIC_PAGES = 200;
    static final int PAGES_PER_UPLOAD = 20;

    public record Stats(long stories, long published, long views, long followers, long comments, long coins) {}
    public record Profile(boolean writer, String penName, boolean banned, LocalDateTime since, Stats stats) {}
    public record CategoryRef(Long id, String name) {}
    public record StoryRow(Long id, String type, String title, String description, String coverImage, String status, String review,
                           String reviewNote, boolean published, long views, long chapters, long pendingChapters,
                           List<CategoryRef> categories, LocalDateTime updatedAt) {}
    // publishAt: giờ hẹn đăng (đã duyệt thì là giờ sẽ tự đăng, chưa duyệt là giờ mong muốn); scheduled = đã duyệt, chờ tới giờ
    public record ChapterRow(Long id, Long number, String title, String review, String reviewNote, boolean published,
                             int length, LocalDateTime updatedAt, LocalDateTime publishAt, boolean scheduled, long pages) {}
    public record PageItem(Long id, int number, String image) {}
    public record ChapterDetail(Long id, Long storyId, String storyTitle, Long number, String title, String content,
                                String review, String reviewNote, boolean published, LocalDateTime publishAt, boolean scheduled,
                                String type, List<PageItem> pages) {}
    // Thống kê một chương: người mở đọc, người đọc xong, bình luận; keep = % người đọc chương 1 còn đọc tới chương này
    public record ChapterStat(Long id, Long number, String title, long readers, long finished, long comments, Integer keep) {}
    // type chỉ dùng lúc tạo truyện: NOVEL (mặc định) hoặc COMIC
    public record StoryForm(String title, String description, List<Long> categoryIds, String status, String type) {}
    public record ChapterForm(String title, String content) {}

    private final EntityManager entities;
    private final CommentFilter filter;
    private final NoticeService notices;
    private final AuthorService authors;
    private final FileUploadService files;

    public WriterService(EntityManager entities, CommentFilter filter, NoticeService notices,
                         AuthorService authors, FileUploadService files) {
        this.entities = entities;
        this.filter = filter;
        this.notices = notices;
        this.authors = authors;
        this.files = files;
    }

    // ---------- Hồ sơ tác giả ----------

    @Transactional(readOnly = true)
    public Profile profile(User user) {
        if (!user.isWriter()) return new Profile(false, null, false, null, null);
        List<Long> ids = entities.createQuery("select s.id from Story s where s.ownerId = :u and s.deletedAt is null", Long.class)
                .setParameter("u", user.getId()).getResultList();
        long published = 0, views = 0, comments = 0, coins = 0;
        if (!ids.isEmpty()) {
            published = entities.createQuery("select count(s) from Story s where s.id in :ids and s.isPublished = true", Long.class)
                    .setParameter("ids", ids).getSingleResult();
            views = entities.createQuery("select coalesce(sum(s.viewCount), 0) from Story s where s.id in :ids", Long.class)
                    .setParameter("ids", ids).getSingleResult();
            comments = entities.createQuery("select count(c) from Comment c where c.story.id in :ids and c.deletedAt is null", Long.class)
                    .setParameter("ids", ids).getSingleResult();
            coins = -entities.createQuery("""
                            select coalesce(sum(t.coins), 0) from CoinTransaction t
                            where t.storyId in :ids and t.status = 'SUCCESS' and t.type in ('DONATE', 'UNLOCK')""", Long.class)
                    .setParameter("ids", ids).getSingleResult();
        }
        Stats stats = new Stats(ids.size(), published, views, authors.followers(user.getPenName()), comments, Math.max(0, coins));
        return new Profile(true, user.getPenName(), user.isWriterBanned(), user.getWriterSince(), stats);
    }

    @Transactional
    public Profile register(User user, String rawName, boolean agreed) {
        if (user.isWriter()) throw bad("Bạn đã là tác giả.");
        if (!agreed) throw bad("Vui lòng đồng ý điều khoản đăng truyện.");
        String name = rawName == null ? "" : rawName.strip().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 40) throw bad("Bút danh dài từ 2 đến 40 ký tự.");
        if (filter.blocked(name)) throw bad("Bút danh có từ ngữ không phù hợp.");
        String key = AuthorService.key(name);
        // Không trùng bút danh tác giả khác hay tên tác giả truyện đã có, để người đọc không nhầm
        boolean taken = entities.createQuery("select u.penName from User u where u.penName is not null", String.class)
                .getResultList().stream().anyMatch(n -> AuthorService.key(n).equals(key))
                || entities.createQuery("select distinct s.authorName from Story s where s.authorName is not null", String.class)
                .getResultList().stream().anyMatch(n -> AuthorService.key(n).equals(key));
        if (taken) throw bad("Bút danh này đã có người dùng, hãy chọn tên khác.");
        user.setPenName(name);
        user.setWriterSince(LocalDateTime.now());
        return profile(user);
    }

    // ---------- Truyện của tôi ----------

    @Transactional(readOnly = true)
    public List<StoryRow> stories(User user) {
        List<Story> list = entities.createQuery("""
                        select s from Story s where s.ownerId = :u and s.deletedAt is null
                        order by coalesce(s.updateAt, s.createAt) desc, s.id desc""", Story.class)
                .setParameter("u", user.getId()).getResultList();
        return list.stream().map(this::row).toList();
    }

    @Transactional(readOnly = true)
    public StoryRow story(User user, Long id) {
        return row(own(user, id));
    }

    @Transactional
    public StoryRow createStory(User user, StoryForm form) {
        writer(user);
        long drafts = entities.createQuery("select count(s) from Story s where s.ownerId = :u and s.deletedAt is null and s.isPublished = false", Long.class)
                .setParameter("u", user.getId()).getSingleResult();
        if (drafts >= MAX_DRAFT_STORIES) throw bad("Bạn có quá nhiều truyện chưa đăng, hãy hoàn thành bớt trước.");
        long today = entities.createQuery("select count(s) from Story s where s.ownerId = :u and s.createAt >= :from", Long.class)
                .setParameter("u", user.getId()).setParameter("from", LocalDateTime.now().minusDays(1)).getSingleResult();
        if (today >= STORIES_PER_DAY) throw tooMany("Mỗi ngày tạo tối đa " + STORIES_PER_DAY + " truyện.");
        Story story = new Story();
        story.setOwnerId(user.getId());
        story.setType(form != null && "COMIC".equals(form.type()) ? "COMIC" : "NOVEL");
        story.setHasChapters(true);
        story.setAuthorName(user.getPenName());
        story.setPublished(false);
        story.setViewCount(0L);
        story.setAuthorNotified(false);
        story.setReview(DRAFT);
        story.setStatus("Đang cập nhật");
        apply(story, form, true);
        story.setSlug(uniqueSlug(story.getTitle()));
        entities.persist(story);
        entities.flush();
        return row(story);
    }

    @Transactional
    public StoryRow updateStory(User user, Long id, StoryForm form) {
        writer(user);
        Story story = own(user, id);
        if (PENDING.equals(story.getReview())) throw bad("Truyện đang chờ duyệt, chưa sửa được.");
        apply(story, form, false);
        // Truyện đã duyệt: sửa thông tin hiện ngay (đã lọc từ cấm), không phải duyệt lại
        if (REJECTED.equals(story.getReview())) story.setReview(DRAFT);
        entities.flush();
        return row(story);
    }

    @Transactional
    public StoryRow cover(User user, Long id, MultipartFile file) {
        writer(user);
        Story story = own(user, id);
        if (file == null || file.isEmpty()) throw bad("Vui lòng chọn ảnh bìa.");
        String old = story.getCoverImage();
        try {
            story.setCoverImage(files.saveImage(file, "covers"));
        } catch (IllegalArgumentException e) {
            throw bad(e.getMessage());
        }
        if (old != null) files.deleteImageAfterCommit(old);
        return row(story);
    }

    // Gửi duyệt truyện mới: kèm các chương nháp đã đủ nội dung
    @Transactional
    public StoryRow submitStory(User user, Long id) {
        writer(user);
        Story story = own(user, id);
        if (APPROVED.equals(story.getReview())) throw bad("Truyện đã được duyệt. Gửi duyệt từng chương mới.");
        if (PENDING.equals(story.getReview())) throw bad("Truyện đang chờ duyệt.");
        if (story.getDescription() == null || story.getDescription().isBlank()) throw bad("Hãy viết mô tả trước khi gửi duyệt.");
        if (story.getCategories().isEmpty()) throw bad("Hãy chọn ít nhất 1 thể loại.");
        List<Chapter> ready = chapters(story).stream()
                .filter(c -> !APPROVED.equals(c.getReview()) && ready(c)).toList();
        if (ready.isEmpty()) throw bad(comic(story) ? "Cần ít nhất 1 chương có trang ảnh."
                : "Cần ít nhất 1 chương dài từ " + MIN_SUBMIT_CHARS + " ký tự trở lên.");
        LocalDateTime now = LocalDateTime.now();
        story.setReview(PENDING);
        story.setReviewNote(null);
        story.setSubmittedAt(now);
        for (Chapter c : ready) {
            c.setReview(PENDING);
            c.setReviewNote(null);
            c.setSubmittedAt(now);
        }
        return row(story);
    }

    // Truyện chưa từng được đăng thì xóa được (vào thùng rác)
    @Transactional
    public void deleteStory(User user, Long id) {
        writer(user);
        Story story = own(user, id);
        if (Boolean.TRUE.equals(story.getPublished()) || APPROVED.equals(story.getReview())) {
            throw bad("Truyện đã đăng, hãy liên hệ quản trị viên nếu muốn gỡ.");
        }
        LocalDateTime now = LocalDateTime.now();
        story.setDeletedAt(now);
        chapters(story).forEach(c -> c.setDeletedAt(now));
    }

    // ---------- Chương ----------

    @Transactional(readOnly = true)
    public List<ChapterRow> chapterRows(User user, Long storyId) {
        return chapters(own(user, storyId)).stream().map(this::row).toList();
    }

    @Transactional(readOnly = true)
    public ChapterDetail chapter(User user, Long id) {
        return detail(ownChapter(user, id));
    }

    @Transactional
    public ChapterDetail createChapter(User user, Long storyId, ChapterForm form) {
        writer(user);
        Story story = own(user, storyId);
        long today = entities.createQuery("""
                        select count(c) from Chapter c where c.story.ownerId = :u and c.createAt >= :from""", Long.class)
                .setParameter("u", user.getId()).setParameter("from", LocalDateTime.now().minusDays(1)).getSingleResult();
        if (today >= CHAPTERS_PER_DAY) throw tooMany("Mỗi ngày thêm tối đa " + CHAPTERS_PER_DAY + " chương.");
        Long last = entities.createQuery("select max(c.chapterNumber) from Chapter c where c.story.id = :s", Long.class)
                .setParameter("s", story.getId()).getSingleResult();
        Chapter chapter = new Chapter();
        chapter.setStory(story);
        chapter.setChapterNumber(last == null ? 1 : last + 1);
        chapter.setPublished(false);
        chapter.setReview(DRAFT);
        apply(chapter, form);
        entities.persist(chapter);
        entities.flush();
        return detail(chapter);
    }

    // Sửa chương đã đăng thì chương ẩn đi chờ duyệt lại
    @Transactional
    public ChapterDetail updateChapter(User user, Long id, ChapterForm form) {
        writer(user);
        Chapter chapter = ownChapter(user, id);
        if (PENDING.equals(chapter.getReview())) throw bad("Chương đang chờ duyệt, chưa sửa được.");
        apply(chapter, form);
        if (!DRAFT.equals(chapter.getReview())) {
            chapter.setReview(DRAFT);
            chapter.setPublished(false);
            // Đang hẹn giờ mà sửa thì bỏ lịch, giữ giờ mong muốn để gửi duyệt lại
            if (chapter.getScheduledAt() != null) {
                chapter.setWantedAt(chapter.getScheduledAt());
                chapter.setScheduledAt(null);
            }
        }
        entities.flush();
        return detail(chapter);
    }

    @Transactional
    public ChapterDetail submitChapter(User user, Long id) {
        writer(user);
        Chapter chapter = ownChapter(user, id);
        Story story = chapter.getStory();
        if (!APPROVED.equals(story.getReview())) throw bad("Hãy gửi duyệt cả truyện trước (ở trang truyện).");
        if (PENDING.equals(chapter.getReview())) throw bad("Chương đang chờ duyệt.");
        if (APPROVED.equals(chapter.getReview())) throw bad("Chương đã được duyệt.");
        if (!ready(chapter)) throw bad(comic(story) ? "Chương cần ít nhất " + MIN_COMIC_PAGES + " trang ảnh."
                : "Chương cần dài từ " + MIN_SUBMIT_CHARS + " ký tự trở lên.");
        chapter.setReview(PENDING);
        chapter.setReviewNote(null);
        chapter.setSubmittedAt(LocalDateTime.now());
        return detail(chapter);
    }

    @Transactional
    public void deleteChapter(User user, Long id) {
        writer(user);
        Chapter chapter = ownChapter(user, id);
        if (chapter.getPublishedAt() != null) throw bad("Chương đã từng đăng, hãy sửa nội dung thay vì xóa.");
        if (PENDING.equals(chapter.getReview())) throw bad("Chương đang chờ duyệt, chưa xóa được.");
        chapter.setDeletedAt(LocalDateTime.now());
    }

    // ---------- Admin duyệt ----------

    @Transactional(readOnly = true)
    public List<Story> pendingStories() {
        return entities.createQuery("select s from Story s where s.review = 'PENDING' and s.deletedAt is null order by s.submittedAt", Story.class)
                .getResultList();
    }

    @Transactional(readOnly = true)
    public List<Chapter> pendingChapters() {
        return entities.createQuery("""
                        select c from Chapter c join fetch c.story s where c.review = 'PENDING' and c.deletedAt is null
                        and s.review = 'APPROVED' and s.deletedAt is null order by c.submittedAt""", Chapter.class)
                .getResultList();
    }

    @Transactional(readOnly = true)
    public List<User> writers() {
        return entities.createQuery("select u from User u where u.penName is not null and u.deletedAt is null order by u.writerSince desc", User.class)
                .setMaxResults(200).getResultList();
    }

    @Transactional(readOnly = true)
    public Map<String, Long> storyCounts() {
        Map<String, Long> counts = new HashMap<>();
        entities.createQuery("select s.ownerId, count(s) from Story s where s.ownerId is not null and s.deletedAt is null group by s.ownerId", Object[].class)
                .getResultList().forEach(r -> counts.put((String) r[0], (Long) r[1]));
        return counts;
    }

    @Transactional(readOnly = true)
    public Story reviewStory(Long id) {
        Story story = entities.find(Story.class, id);
        if (story == null || story.getOwnerId() == null || story.getDeletedAt() != null) throw notFound("Không tìm thấy truyện.");
        story.getCategories().size();
        return story;
    }

    @Transactional(readOnly = true)
    public List<Chapter> reviewChapters(Story story) {
        return chapters(story);
    }

    @Transactional(readOnly = true)
    public Chapter reviewChapter(Long id) {
        Chapter chapter = entities.find(Chapter.class, id);
        if (chapter == null || chapter.getDeletedAt() != null || chapter.getStory().getOwnerId() == null) {
            throw notFound("Không tìm thấy chương.");
        }
        chapter.getStory().getTitle();
        return chapter;
    }

    public boolean hasBannedWords(String text) {
        return filter.blocked(text);
    }

    // Duyệt truyện: đăng truyện cùng các chương đang chờ duyệt của nó
    @Transactional
    public String approveStory(Long id) {
        Story story = reviewStory(id);
        if (!PENDING.equals(story.getReview())) throw bad("Truyện không ở trạng thái chờ duyệt.");
        story.setReview(APPROVED);
        story.setReviewNote(null);
        story.setPublished(true);
        int count = 0;
        for (Chapter c : chapters(story)) {
            if (PENDING.equals(c.getReview())) {
                c.setReview(APPROVED);
                if (!release(c)) count++;
            }
        }
        entities.flush();
        authors.storyPublished(story);
        tell(story, "Truyện \"" + story.getTitle() + "\" đã được duyệt",
                "Truyện đã hiện cho mọi người đọc cùng " + count + " chương.");
        return story.getTitle();
    }

    @Transactional
    public String rejectStory(Long id, String note) {
        Story story = reviewStory(id);
        if (!PENDING.equals(story.getReview())) throw bad("Truyện không ở trạng thái chờ duyệt.");
        String reason = reason(note);
        story.setReview(REJECTED);
        story.setReviewNote(reason);
        for (Chapter c : chapters(story)) {
            if (PENDING.equals(c.getReview())) c.setReview(DRAFT);
        }
        tell(story, "Truyện \"" + story.getTitle() + "\" chưa được duyệt", "Lý do: " + reason);
        return story.getTitle();
    }

    @Transactional
    public String approveChapter(Long id) {
        Chapter chapter = reviewChapter(id);
        if (!PENDING.equals(chapter.getReview())) throw bad("Chương không ở trạng thái chờ duyệt.");
        if (!APPROVED.equals(chapter.getStory().getReview())) throw bad("Truyện của chương này chưa được duyệt.");
        chapter.setReview(APPROVED);
        chapter.setReviewNote(null);
        boolean later = release(chapter);
        tell(chapter.getStory(), "Chương " + chapter.getChapterNumber() + " đã được duyệt",
                "Chương " + chapter.getChapterNumber() + " của \"" + chapter.getStory().getTitle() + "\" "
                        + (later ? "sẽ tự đăng lúc " + WHEN.format(chapter.getScheduledAt()) + "." : "đã đăng."));
        return chapter.getStory().getTitle() + " · chương " + chapter.getChapterNumber();
    }

    @Transactional
    public String rejectChapter(Long id, String note) {
        Chapter chapter = reviewChapter(id);
        if (!PENDING.equals(chapter.getReview())) throw bad("Chương không ở trạng thái chờ duyệt.");
        String reason = reason(note);
        chapter.setReview(REJECTED);
        chapter.setReviewNote(reason);
        tell(chapter.getStory(), "Chương " + chapter.getChapterNumber() + " chưa được duyệt", "Lý do: " + reason);
        return chapter.getStory().getTitle() + " · chương " + chapter.getChapterNumber();
    }

    @Transactional
    public String ban(String userId, boolean on) {
        User user = entities.find(User.class, userId);
        if (user == null || !user.isWriter()) throw notFound("Không tìm thấy tác giả.");
        user.setWriterBanned(on);
        notices.send(user, Notice.WRITER, on ? "Quyền tác giả đã bị khóa" : "Quyền tác giả đã được mở lại",
                on ? "Bạn tạm thời không thể đăng hoặc sửa truyện." : "Bạn có thể tiếp tục đăng truyện.", null);
        return user.getPenName();
    }

    // ---------- Phần dùng chung ----------

    public User writer(User user) {
        if (!user.isWriter()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Hãy đăng ký làm tác giả trước.");
        if (user.isWriterBanned()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Quyền tác giả của bạn đã bị khóa.");
        return user;
    }

    public Story own(User user, Long id) {
        Story story = id == null ? null : entities.find(Story.class, id);
        if (story == null || story.getDeletedAt() != null || !user.getId().equals(story.getOwnerId())) {
            throw notFound("Không tìm thấy truyện.");
        }
        return story;
    }

    public Chapter ownChapter(User user, Long id) {
        Chapter chapter = id == null ? null : entities.find(Chapter.class, id);
        if (chapter == null || chapter.getDeletedAt() != null || chapter.getStory() == null
                || !user.getId().equals(chapter.getStory().getOwnerId())) {
            throw notFound("Không tìm thấy chương.");
        }
        return chapter;
    }

    private void apply(Story story, StoryForm form, boolean creating) {
        if (form == null) throw bad("Thiếu thông tin truyện.");
        if (creating || form.title() != null) {
            String title = form.title() == null ? "" : form.title().strip().replaceAll("\\s+", " ");
            if (title.isEmpty()) throw bad("Vui lòng đặt tên truyện.");
            if (title.length() > 200) throw bad("Tên truyện tối đa 200 ký tự.");
            if (filter.blocked(title)) throw bad("Tên truyện có từ ngữ không phù hợp.");
            story.setTitle(title);
        }
        if (form.description() != null) {
            String text = form.description().strip();
            if (text.length() > 255) throw bad("Mô tả tối đa 255 ký tự.");
            if (filter.blocked(text)) throw bad("Mô tả có từ ngữ không phù hợp.");
            story.setDescription(text.isEmpty() ? null : text);
        }
        if (form.status() != null) {
            if (!"Đang cập nhật".equals(form.status()) && !"Hoàn thành".equals(form.status())) throw bad("Trạng thái không hợp lệ.");
            story.setStatus(form.status());
        }
        if (form.categoryIds() != null) {
            Set<Long> ids = new LinkedHashSet<>(form.categoryIds());
            if (ids.size() > 3) throw bad("Chọn tối đa 3 thể loại.");
            List<Category> found = ids.isEmpty() ? List.of() : entities.createQuery(
                            "select c from Category c where c.id in :ids and c.status = true", Category.class)
                    .setParameter("ids", ids).getResultList();
            if (found.size() != ids.size()) throw bad("Thể loại không hợp lệ.");
            story.setCategories(new LinkedHashSet<>(found));
        }
    }

    static final java.time.format.DateTimeFormatter WHEN = java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    static final int MIN_SCHEDULE_MINUTES = 10;
    static final int MAX_SCHEDULE_DAYS = 60;

    // Duyệt xong: có giờ hẹn còn ở tương lai thì chờ tới giờ (ChapterScheduleService đăng), không thì đăng ngay.
    // Trả true nếu chương được hẹn giờ.
    private boolean release(Chapter chapter) {
        LocalDateTime wanted = chapter.getWantedAt();
        chapter.setWantedAt(null);
        if (wanted != null && wanted.isAfter(LocalDateTime.now())) {
            chapter.setPublished(false);
            chapter.setScheduledAt(wanted);
            return true;
        }
        chapter.setPublished(true);
        chapter.setScheduledAt(null);
        if (chapter.getPublishedAt() == null) chapter.setPublishedAt(LocalDateTime.now());
        return false;
    }

    // Hẹn giờ đăng chương. at = null để bỏ hẹn; chương đã duyệt đang chờ giờ mà bỏ hẹn thì đăng ngay.
    @Transactional
    public ChapterDetail schedule(User user, Long id, LocalDateTime at) {
        writer(user);
        Chapter chapter = ownChapter(user, id);
        if (Boolean.TRUE.equals(chapter.getPublished())) throw bad("Chương đã đăng rồi.");
        LocalDateTime now = LocalDateTime.now();
        if (at != null) {
            if (at.isBefore(now.plusMinutes(MIN_SCHEDULE_MINUTES))) throw bad("Giờ đăng phải sau bây giờ ít nhất " + MIN_SCHEDULE_MINUTES + " phút.");
            if (at.isAfter(now.plusDays(MAX_SCHEDULE_DAYS))) throw bad("Chỉ hẹn trước tối đa " + MAX_SCHEDULE_DAYS + " ngày.");
        }
        if (APPROVED.equals(chapter.getReview())) {
            if (at == null) release(chapter);
            else chapter.setScheduledAt(at);
        } else {
            chapter.setWantedAt(at);
        }
        entities.flush();
        return detail(chapter);
    }

    // Thống kê theo chương của truyện, chỉ chương đã đăng
    @Transactional(readOnly = true)
    public List<ChapterStat> chapterStats(User user, Long storyId) {
        Story story = own(user, storyId);
        List<Chapter> list = chapters(story).stream().filter(c -> Boolean.TRUE.equals(c.getPublished())).toList();
        if (list.isEmpty()) return List.of();
        List<Long> ids = list.stream().map(Chapter::getId).toList();
        Map<Long, Long> readers = counts("select d.chapterId, count(distinct d.userId) from DailyRead d where d.chapterId in :ids group by d.chapterId", ids);
        Map<Long, Long> finished = counts("select m.chapterId, count(m) from ReadMark m where m.chapterId in :ids group by m.chapterId", ids);
        Map<Long, Long> comments = counts("""
                select c.chapter.id, count(c) from Comment c where c.chapter.id in :ids and c.deletedAt is null
                  and c.status = true group by c.chapter.id""", ids);
        long first = readers.getOrDefault(list.getFirst().getId(), 0L);
        return list.stream().map(c -> {
            long r = readers.getOrDefault(c.getId(), 0L);
            Integer keep = first == 0 ? null : (int) Math.min(100, Math.round(r * 100.0 / first));
            return new ChapterStat(c.getId(), c.getChapterNumber(), c.getTitle(), r, finished.getOrDefault(c.getId(), 0L),
                    comments.getOrDefault(c.getId(), 0L), keep);
        }).toList();
    }

    private Map<Long, Long> counts(String jpql, List<Long> ids) {
        Map<Long, Long> map = new java.util.HashMap<>();
        for (Object[] row : entities.createQuery(jpql, Object[].class).setParameter("ids", ids).getResultList()) {
            map.put((Long) row[0], ((Number) row[1]).longValue());
        }
        return map;
    }

    private void apply(Chapter chapter, ChapterForm form) {
        if (form == null) throw bad("Thiếu nội dung chương.");
        String title = form.title() == null ? "" : form.title().strip().replaceAll("\\s+", " ");
        if (title.isEmpty()) title = "Chương " + chapter.getChapterNumber();
        if (title.length() > 200) throw bad("Tên chương tối đa 200 ký tự.");
        if (filter.blocked(title)) throw bad("Tên chương có từ ngữ không phù hợp.");
        String content = form.content() == null ? "" : form.content().replace("\r\n", "\n").strip();
        if (content.length() > MAX_CHAPTER_CHARS) throw bad("Mỗi chương tối đa " + MAX_CHAPTER_CHARS + " ký tự.");
        chapter.setTitle(title);
        chapter.setContent(content.isEmpty() ? null : content);
    }

    private List<Chapter> chapters(Story story) {
        return entities.createQuery("select c from Chapter c where c.story.id = :s and c.deletedAt is null order by c.chapterNumber", Chapter.class)
                .setParameter("s", story.getId()).getResultList();
    }

    private StoryRow row(Story s) {
        List<Chapter> list = chapters(s);
        return new StoryRow(s.getId(), s.getType(), s.getTitle(), s.getDescription(), s.getCoverImage(), s.getStatus(), s.getReview(),
                s.getReviewNote(), Boolean.TRUE.equals(s.getPublished()), s.getViewCount() == null ? 0 : s.getViewCount(),
                list.size(), list.stream().filter(c -> PENDING.equals(c.getReview())).count(),
                s.getCategories().stream().map(c -> new CategoryRef(c.getId(), c.getName())).toList(),
                s.getUpdateAt() != null ? s.getUpdateAt() : s.getCreateAt());
    }

    private ChapterRow row(Chapter c) {
        return new ChapterRow(c.getId(), c.getChapterNumber(), c.getTitle(), c.getReview(), c.getReviewNote(),
                Boolean.TRUE.equals(c.getPublished()), length(c), c.getUpdateAt() != null ? c.getUpdateAt() : c.getCreateAt(),
                publishAt(c), c.getScheduledAt() != null, comic(c.getStory()) ? pageCount(c) : 0);
    }

    private ChapterDetail detail(Chapter c) {
        return new ChapterDetail(c.getId(), c.getStory().getId(), c.getStory().getTitle(), c.getChapterNumber(), c.getTitle(),
                c.getContent(), c.getReview(), c.getReviewNote(), Boolean.TRUE.equals(c.getPublished()),
                publishAt(c), c.getScheduledAt() != null, c.getStory().getType(), pages(c));
    }

    private static LocalDateTime publishAt(Chapter c) {
        if (Boolean.TRUE.equals(c.getPublished())) return null;
        return c.getScheduledAt() != null ? c.getScheduledAt() : c.getWantedAt();
    }

    private static boolean comic(Story story) {
        return "COMIC".equals(story.getType());
    }

    private boolean ready(Chapter c) {
        return comic(c.getStory()) ? pageCount(c) >= MIN_COMIC_PAGES : length(c) >= MIN_SUBMIT_CHARS;
    }

    private long pageCount(Chapter c) {
        return entities.createQuery("select count(p) from ChapterPage p where p.chapter.id = :c and p.deletedAt is null", Long.class)
                .setParameter("c", c.getId()).getSingleResult();
    }

    private List<PageItem> pages(Chapter c) {
        if (!comic(c.getStory())) return List.of();
        return entities.createQuery("""
                        select p from ChapterPage p where p.chapter.id = :c and p.deletedAt is null order by p.pageNumber, p.id""",
                        com.yomii_app.backend.entity.ChapterPage.class)
                .setParameter("c", c.getId()).getResultList().stream()
                .map(p -> new PageItem(p.getId(), p.getPageNumber() == null ? 0 : p.getPageNumber(), p.getImageUrl())).toList();
    }

    // Sửa trang ảnh của chương đã duyệt: chương về nháp, ẩn đi chờ duyệt lại (như sửa chữ)
    private void editable(Chapter chapter) {
        if (!comic(chapter.getStory())) throw bad("Truyện chữ không có trang ảnh.");
        if (PENDING.equals(chapter.getReview())) throw bad("Chương đang chờ duyệt, chưa sửa được.");
        if (!DRAFT.equals(chapter.getReview())) {
            chapter.setReview(DRAFT);
            chapter.setPublished(false);
            if (chapter.getScheduledAt() != null) {
                chapter.setWantedAt(chapter.getScheduledAt());
                chapter.setScheduledAt(null);
            }
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.service.ChapterPageService chapterPages;

    @Transactional
    public ChapterDetail addPages(User user, Long id, List<MultipartFile> images) {
        writer(user);
        Chapter chapter = ownChapter(user, id);
        editable(chapter);
        List<MultipartFile> list = images == null ? List.of() : images.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (list.isEmpty()) throw bad("Vui lòng chọn ảnh.");
        if (list.size() > PAGES_PER_UPLOAD) throw bad("Mỗi lần tải tối đa " + PAGES_PER_UPLOAD + " ảnh.");
        if (pageCount(chapter) + list.size() > MAX_COMIC_PAGES) throw bad("Mỗi chương tối đa " + MAX_COMIC_PAGES + " trang.");
        try {
            chapterPages.createChapterPages(chapter.getStory().getId(), chapter.getId(), list);
        } catch (IllegalArgumentException e) {
            throw bad(e.getMessage());
        } catch (IllegalStateException e) {
            throw bad(e.getMessage());
        }
        entities.flush();
        return detail(chapter);
    }

    @Transactional
    public ChapterDetail deletePage(User user, Long pageId) {
        Chapter chapter = pageChapter(user, pageId);
        editable(chapter);
        chapterPages.deleteChapterPage(pageId);
        entities.flush();
        return detail(chapter);
    }

    @Transactional
    public ChapterDetail movePage(User user, Long pageId, String direction) {
        Chapter chapter = pageChapter(user, pageId);
        editable(chapter);
        try {
            chapterPages.moveChapterPage(pageId, direction);
        } catch (IllegalArgumentException e) {
            throw bad(e.getMessage());
        }
        entities.flush();
        return detail(chapter);
    }

    private Chapter pageChapter(User user, Long pageId) {
        writer(user);
        var page = pageId == null ? null : entities.find(com.yomii_app.backend.entity.ChapterPage.class, pageId);
        if (page == null || page.getDeletedAt() != null || page.getChapter() == null) throw notFound("Không tìm thấy trang.");
        return ownChapter(user, page.getChapter().getId());
    }

    private static int length(Chapter c) {
        return c.getContent() == null ? 0 : c.getContent().length();
    }

    private void tell(Story story, String title, String body) {
        User owner = entities.find(User.class, story.getOwnerId());
        if (owner != null && owner.getDeletedAt() == null) notices.send(owner, Notice.WRITER, title, body, story.getId());
    }

    private String uniqueSlug(String title) {
        String base = Normalizer.normalize(title, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.isEmpty()) base = "truyen";
        if (base.length() > 180) base = base.substring(0, 180);
        String slug = base;
        for (int i = 2; exists(slug); i++) slug = base + "-" + i;
        return slug;
    }

    private boolean exists(String slug) {
        return !entities.createQuery("select s.id from Story s where s.slug = :slug", Long.class)
                .setParameter("slug", slug).setMaxResults(1).getResultList().isEmpty();
    }

    private static String reason(String note) {
        String text = note == null ? "" : note.strip();
        if (text.isEmpty()) throw bad("Vui lòng ghi lý do để tác giả biết cần sửa gì.");
        return text.length() > 255 ? text.substring(0, 255) : text;
    }

    static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    static ResponseStatusException tooMany(String message) {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, message);
    }
}
