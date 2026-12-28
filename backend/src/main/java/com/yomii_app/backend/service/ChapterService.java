package com.yomii_app.backend.service;

import com.yomii_app.backend.exception.ResourceNotFoundException;

import com.yomii_app.backend.dto.request.ChapterCreationRequest;
import com.yomii_app.backend.dto.request.ChapterUpdateRequest;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.ChapterPageRepository;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.time.LocalDateTime;

@Service
public class ChapterService {
    @Autowired
    private ChapterRepository chapterRepository;

    @Autowired
    private StoryService storyService;

    @Autowired
    private StoryRepository storyRepository;

    @Autowired
    private ChapterPageRepository chapterPageRepository;

    @Autowired
    private ReadingHistoryRepository readingHistoryRepository;

    @Autowired
    private FileUploadService fileUploadService;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    @Transactional
    public Chapter createChapter(ChapterCreationRequest request){
        validateChapter(request.getStoryId(), request.getTitle(), request.getChapterNumber(), request.getPublished());
        if (!storyService.getStory(request.getStoryId()).getHasChapters()) {
            throw new IllegalArgumentException("Truyện 1 tập chỉ có một nội dung, không thêm chương được.");
        }
        Story target = storyService.getStory(request.getStoryId());
        if ("Hoàn thành".equals(target.getStatus()) && !Boolean.TRUE.equals(request.getConfirmCompleted())) {
            throw new IllegalStateException("Truyện \"" + target.getTitle() + "\" đã hoàn thành. Hãy xác nhận trước khi thêm chương.");
        }
        if ("Hoàn thành".equals(target.getStatus()) && Boolean.TRUE.equals(request.getReopenStory())) {
            target.setStatus("Đang cập nhật");
        }
        validateChapterContent(request.getStoryId(), request.getContent(),
                request.getScheduledAt() != null || Boolean.TRUE.equals(request.getPublished()));
        validateUniqueChapterNumber(request.getStoryId(), request.getChapterNumber(), null);
        Chapter chapter = new Chapter();

        chapter.setContent("NOVEL".equals(storyService.getStory(request.getStoryId()).getType()) ? request.getContent() : null);
        chapter.setStory(storyService.getStory(request.getStoryId()));
        chapter.setTitle(request.getTitle().strip());
        chapter.setChapterNumber(request.getChapterNumber());
        chapter.setPublished(request.getPublished());
        applySchedule(chapter, request.getScheduledAt());
        applyEarlyAccess(chapter, request.getEarlyAccess(), request.getFreeAt());

        return chapterRepository.save(chapter);
    }

    public List<Chapter> getChapters(){
        return chapterRepository.findByDeletedAtIsNull();
    }

    public List<Chapter> getChapters(Long storyId) {
        return chapterRepository.findByStory_IdAndDeletedAtIsNullOrderByChapterNumberAsc(storyId);
    }

    // Số chương mỗi trang trong danh sách quản trị
    public static final int ADMIN_PAGE_SIZE = 50;

    // Một trang chương của truyện; số trang vượt quá thì trả trang cuối
    public org.springframework.data.domain.Page<Chapter> getChapterPage(Long storyId, int page) {
        var sort = org.springframework.data.domain.Sort.by("chapterNumber", "id");
        var result = chapterRepository.findByStory_IdAndDeletedAtIsNull(storyId,
                org.springframework.data.domain.PageRequest.of(Math.max(page, 0), ADMIN_PAGE_SIZE, sort));
        if (result.getTotalPages() > 0 && result.getNumber() >= result.getTotalPages()) {
            result = chapterRepository.findByStory_IdAndDeletedAtIsNull(storyId,
                    org.springframework.data.domain.PageRequest.of(result.getTotalPages() - 1, ADMIN_PAGE_SIZE, sort));
        }
        return result;
    }

    // Trang chứa chương này, để mở lại form sửa ở đúng trang khi lưu lỗi
    public int pageOfChapter(Long chapterId) {
        Chapter chapter = chapterRepository.findById(chapterId).orElse(null);
        if (chapter == null || chapter.getStory() == null || chapter.getChapterNumber() == null) {
            return 0;
        }
        long before = chapterRepository.countBefore(chapter.getStory().getId(), chapter.getChapterNumber(), chapter.getId());
        return (int) (before / ADMIN_PAGE_SIZE);
    }

    // Số chương đang dùng của từng truyện, đếm trong DB thay vì tải mọi chương
    public Map<Long, Long> countChaptersByStory() {
        Map<Long, Long> counts = new LinkedHashMap<>();
        chapterRepository.countActiveByStory().forEach(row -> counts.put((Long) row[0], (Long) row[1]));
        return counts;
    }

    public Map<Long, Long> nextChapterNumbers() {
        Map<Long, Long> next = new LinkedHashMap<>();
        chapterRepository.maxChapterNumberByStory().forEach(row -> {
            Long last = (Long) row[1];
            if (last != null && last < Long.MAX_VALUE) next.put((Long) row[0], last + 1);
        });
        return next;
    }

    // Chương truyện tranh đang dùng, sắp theo số chương
    public List<Chapter> getComicChapters() {
        return chapterRepository.findActiveComicChapters().stream()
                .sorted(java.util.Comparator.comparing(Chapter::getChapterNumber,
                        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
    }

    public Chapter getChapter(Long id){
        return chapterRepository.findById(id).orElseThrow(()->new ResourceNotFoundException("Không tìm thấy chương truyện."));
    }

    @Transactional
    public Chapter updateChapter(Long chapterId, ChapterUpdateRequest request){
        Chapter current = getChapter(chapterId);
        boolean single = current.getStory() != null && !current.getStory().getHasChapters();
        boolean toSingle = request.getStoryId() != null && request.getStoryId() > 0
                && !storyService.getStory(request.getStoryId()).getHasChapters();
        if ((single || toSingle) && (current.getStory() == null
                || !current.getStory().getId().equals(request.getStoryId()))) {
            throw new IllegalArgumentException("Không thể chuyển nội dung của truyện 1 tập sang truyện khác.");
        }
        if (single) {
            // Số chương và trạng thái đăng đi theo truyện
            request.setChapterNumber(1L);
            request.setPublished(current.getStory().getPublished());
            request.setScheduledAt(null);
            request.setEarlyAccess(false);
        }
        validateChapter(request.getStoryId(), request.getTitle(), request.getChapterNumber(), request.getPublished());
        validateChapterContent(request.getStoryId(), request.getContent(),
                request.getScheduledAt() != null || Boolean.TRUE.equals(request.getPublished()));
        validateUniqueChapterNumber(request.getStoryId(), request.getChapterNumber(), chapterId);
        Chapter chapter = getChapter(chapterId);
        if (chapter.getStory() != null && !chapter.getStory().getType().equals(storyService.getStory(request.getStoryId()).getType())) {
            throw new IllegalArgumentException("Không thể chuyển chương giữa truyện tranh và truyện chữ.");
        }

        Story target = storyService.getStory(request.getStoryId());
        boolean storyChanged = chapter.getStory() == null
                || !chapter.getStory().getId().equals(target.getId());
        chapter.setContent("NOVEL".equals(target.getType()) ? request.getContent() : null);
        chapter.setStory(target);
        chapter.setTitle(request.getTitle().strip());
        chapter.setChapterNumber(request.getChapterNumber());
        chapter.setPublished(request.getPublished());
        applySchedule(chapter, request.getScheduledAt());
        applyEarlyAccess(chapter, request.getEarlyAccess(), request.getFreeAt());

        if (storyChanged) {
            // Lịch sử đi theo chương, kể cả bản ghi đang trong thùng rác.
            var histories = readingHistoryRepository.findByChapter_Id(chapterId);
            histories.forEach(history -> history.setStory(target));
            readingHistoryRepository.saveAll(histories);
        }
        return chapterRepository.save(chapter);
    }

    // Chuyển chương vào thùng rác, kéo theo các trang và lịch sử đọc của chương (Q13)
    @Transactional
    public void deleteChapter(Long chapterId){
        Chapter chapter = getChapter(chapterId);
        checkNotSingleChapter(chapter);
        if (chapter.getDeletedAt() != null) {
            return;
        }
        LocalDateTime now = Trash.now();
        chapter.setDeletedAt(now);
        chapterRepository.save(chapter);
        chapterPageRepository.saveAll(Trash.moveIn(chapterPageRepository.findByChapter_Id(chapterId),
                ChapterPage::getDeletedAt, ChapterPage::setDeletedAt, now));
        readingHistoryRepository.saveAll(Trash.moveIn(readingHistoryRepository.findByChapter_Id(chapterId),
                com.yomii_app.backend.entity.ReadingHistory::getDeletedAt,
                com.yomii_app.backend.entity.ReadingHistory::setDeletedAt, now));
    }

    // Số dữ liệu đi kèm chương, dùng cho hộp xác nhận (scope giống StoryService.countStoryData)
    public Map<String, Long> countChapterData(Chapter chapter, String scope) {
        Long chapterId = chapter.getId();
        LocalDateTime time = chapter.getDeletedAt();
        Map<String, Long> counts = new LinkedHashMap<>();
        StoryService.putCount(counts, "Trang ảnh", switch (scope) {
            case "active" -> chapterPageRepository.countByChapter_IdAndDeletedAtIsNull(chapterId);
            case "restore" -> time == null ? 0 : chapterPageRepository.countByChapter_IdAndDeletedAt(chapterId, time);
            default -> chapterPageRepository.countByChapter_Id(chapterId);
        });
        StoryService.putCount(counts, "Lịch sử đọc", switch (scope) {
            case "active" -> readingHistoryRepository.countByChapter_IdAndDeletedAtIsNull(chapterId);
            case "restore" -> time == null ? 0 : readingHistoryRepository.countByChapter_IdAndDeletedAt(chapterId, time);
            default -> readingHistoryRepository.countByChapter_Id(chapterId);
        });
        return counts;
    }

    public List<Chapter> getDeletedChapters() {
        return chapterRepository.findByDeletedAtIsNotNull();
    }

    // Xóa vĩnh viễn chương cùng các trang và lịch sử đọc của chương
    @Transactional
    public void deleteForceChapter(Long chapterId) {
        Chapter chapter = getChapter(chapterId);

        if (chapter.getDeletedAt() == null) {
            throw new IllegalStateException(
                    "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn"
            );
        }
        checkNotSingleChapter(chapter);

        List<ChapterPage> pages = chapterPageRepository.findByChapter_Id(chapterId);
        readingHistoryRepository.deleteAll(readingHistoryRepository.findByChapter_Id(chapterId));
        // Lượt mở khóa chỉ thuộc chương này; giao dịch giữ lại để đối soát (còn tên chương)
        entityManager.createQuery("delete from ChapterUnlock u where u.chapter.id = :id").setParameter("id", chapterId).executeUpdate();
        entityManager.createQuery("update CoinTransaction t set t.chapter = null where t.chapter.id = :id").setParameter("id", chapterId).executeUpdate();
        // Bình luận cuối chương (GM20) đi theo chương, kèm trả lời, lượt thích và báo cáo về chúng
        String chapterComments = "select c.id from Comment c where c.chapter.id = :id";
        entityManager.createQuery("delete from CommentLike l where l.comment.id in (" + chapterComments + ")").setParameter("id", chapterId).executeUpdate();
        entityManager.createQuery("delete from Report r where r.comment.id in (" + chapterComments + ")").setParameter("id", chapterId).executeUpdate();
        entityManager.createQuery("update Comment c set c.parent = null where c.chapter.id = :id").setParameter("id", chapterId).executeUpdate();
        entityManager.createQuery("delete from Comment c where c.chapter.id = :id").setParameter("id", chapterId).executeUpdate();
        chapterPageRepository.deleteAll(pages);
        chapterRepository.delete(chapter);
        chapterRepository.flush();

        pages.stream().map(ChapterPage::getImageUrl).distinct().forEach(this::deleteUnusedPageImageAfterCommit);
    }

    // Giữ lại ảnh nếu còn trang khác đang dùng
    private void deleteUnusedPageImageAfterCommit(String imageUrl) {
        if (imageUrl != null && imageUrl.startsWith("/uploads/pages/")
                && chapterPageRepository.countByImageUrl(imageUrl) == 0) {
            fileUploadService.deleteImageAfterCommit(imageUrl);
        }
    }

    // Chương của truyện 1 tập đi cùng truyện, không xóa riêng
    private void checkNotSingleChapter(Chapter chapter) {
        if (chapter.getStory() != null && Boolean.FALSE.equals(chapter.getStory().getHasChapters())) {
            throw new IllegalStateException("Đây là nội dung của truyện 1 tập. Hãy xóa truyện thay vì xóa chương.");
        }
    }

    // Khôi phục chương cùng các trang bị xóa cùng lúc với chương
    @Transactional
    public void restoreChapter(Long chapterId) {
        Chapter chapter = getChapter(chapterId);
        LocalDateTime time = chapter.getDeletedAt();
        if (time == null) {
            return;
        }
        if (chapter.getStory() != null && chapter.getStory().getDeletedAt() != null) {
            throw new IllegalArgumentException("Truyện của chương này đang trong thùng rác. Hãy khôi phục truyện trước.");
        }

        validateUniqueChapterNumber(chapter.getStory().getId(), chapter.getChapterNumber(), chapterId);
        chapter.setDeletedAt(null);
        chapterRepository.save(chapter);
        chapterPageRepository.saveAll(Trash.restore(chapterPageRepository.findByChapter_Id(chapterId),
                ChapterPage::getDeletedAt, ChapterPage::setDeletedAt, time));
        // Lịch sử của người dùng còn trong thùng rác thì chờ người dùng được khôi phục
        readingHistoryRepository.saveAll(Trash.restore(readingHistoryRepository.findByChapter_Id(chapterId),
                com.yomii_app.backend.entity.ReadingHistory::getDeletedAt,
                com.yomii_app.backend.entity.ReadingHistory::setDeletedAt, time,
                item -> Trash.heldBy(item.getUser() == null ? null : item.getUser().getDeletedAt())));
    }

    private void validateUniqueChapterNumber(Long storyId, Long number, Long excludedId) {
        if (storyId == null || storyId < 1 || number == null || number < 1) {
            throw new IllegalArgumentException("Vui lòng chọn truyện và số chương từ 1 trở lên.");
        }
        storyRepository.findByIdForChapterUpdate(storyId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy truyện."));
        boolean duplicate = excludedId == null
                ? chapterRepository.existsByStory_IdAndChapterNumber(storyId, number)
                : chapterRepository.existsByStory_IdAndChapterNumberAndIdNot(storyId, number, excludedId);
        if (duplicate) {
            throw new IllegalArgumentException("Truyện này đã có chương " + number
                    + " (kể cả trong thùng rác). Vui lòng chọn số chương khác.");
        }
    }

    // GA22: lên lịch hàng loạt. Các chương xếp theo số chương; chương đầu đăng lúc startAt, mỗi chương sau cách intervalHours giờ.
    // early: keep (giữ nguyên), on (bật đọc sớm, mở miễn phí sau freeDays ngày kể từ giờ đăng), off (tắt đọc sớm).
    // Chương không áp dụng được (đã đăng, chưa có nội dung, thuộc 5 chương miễn phí) thì bỏ qua và báo lại.
    public static final int BULK_MAX = 200;

    @Transactional
    public String bulkSchedule(Long storyId, List<Long> chapterIds, LocalDateTime startAt, Integer intervalHours,
                               String early, Integer freeDays) {
        if (storyId == null) throw new IllegalArgumentException("Vui lòng chọn truyện.");
        Story story = storyService.getStory(storyId);
        if (story.getDeletedAt() != null || !Boolean.TRUE.equals(story.getHasChapters())) {
            throw new IllegalArgumentException("Truyện này không lên lịch chương hàng loạt được.");
        }
        List<Long> ids = chapterIds == null ? List.of() : chapterIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) throw new IllegalArgumentException("Chọn ít nhất một chương.");
        if (ids.size() > BULK_MAX) throw new IllegalArgumentException("Mỗi lần chọn tối đa " + BULK_MAX + " chương.");
        String mode = early == null || early.isBlank() ? "keep" : early.strip();
        if (!List.of("keep", "on", "off").contains(mode)) throw new IllegalArgumentException("Chế độ đọc sớm không hợp lệ.");
        if (startAt == null && "keep".equals(mode)) {
            throw new IllegalArgumentException("Chọn giờ đăng hoặc đổi chế độ đọc sớm.");
        }
        int interval = intervalHours == null ? 0 : intervalHours;
        if (interval < 0 || interval > 24 * 30) throw new IllegalArgumentException("Khoảng cách giữa các chương từ 0 đến 720 giờ.");
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = startAt == null ? null : startAt.withSecond(0).withNano(0);
        if (start != null && !start.isAfter(now)) throw new IllegalArgumentException("Giờ đăng phải sau thời điểm hiện tại.");
        int days = freeDays == null ? 7 : freeDays;
        if ("on".equals(mode) && (days < 1 || days > 90)) {
            throw new IllegalArgumentException("Số ngày đọc sớm từ 1 đến 90.");
        }

        List<Chapter> chapters = chapterRepository.findAllById(ids).stream()
                .sorted(java.util.Comparator.comparing(Chapter::getChapterNumber, java.util.Comparator.nullsLast(Long::compare)))
                .toList();
        if (chapters.size() != ids.size() || chapters.stream().anyMatch(c -> c.getDeletedAt() != null
                || c.getStory() == null || !storyId.equals(c.getStory().getId()))) {
            throw new IllegalArgumentException("Có chương không thuộc truyện này hoặc đã nằm trong thùng rác.");
        }
        boolean novel = "NOVEL".equals(story.getType());
        int scheduled = 0;
        int earlyChanged = 0;
        List<String> notScheduled = new ArrayList<>();
        List<String> notEarly = new ArrayList<>();
        LocalDateTime slot = start;
        for (Chapter chapter : chapters) {
            String name = "chương " + chapter.getChapterNumber();
            if (slot != null) {
                if (chapter.getPublishedAt() != null || Boolean.TRUE.equals(chapter.getPublished())) {
                    notScheduled.add(name + " (đã đăng)");
                } else if (novel && (chapter.getContent() == null || chapter.getContent().isBlank())) {
                    notScheduled.add(name + " (chưa có nội dung)");
                } else {
                    chapter.setPublished(false);
                    chapter.setScheduledAt(slot);
                    scheduled++;
                    slot = slot.plusHours(interval);
                }
            }
            if ("off".equals(mode) && Boolean.TRUE.equals(chapter.getEarlyAccess())) {
                applyEarlyAccess(chapter, false, null);
                earlyChanged++;
            } else if ("on".equals(mode)) {
                if (chapter.getChapterNumber() != null && chapter.getChapterNumber() <= Chapter.FREE_CHAPTERS) {
                    notEarly.add(name + " (" + Chapter.FREE_CHAPTERS + " chương đầu luôn miễn phí)");
                } else {
                    LocalDateTime base = chapter.getScheduledAt() != null ? chapter.getScheduledAt() : now;
                    chapter.setEarlyAccess(true);
                    chapter.setCoinPrice(Chapter.UNLOCK_PRICE);
                    chapter.setFreeAt(base.plusDays(days).withSecond(0).withNano(0));
                    earlyChanged++;
                }
            }
        }
        chapterRepository.saveAll(chapters);

        List<String> parts = new ArrayList<>();
        java.time.format.DateTimeFormatter format = java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
        if (start != null) {
            parts.add(scheduled == 0 ? "Không hẹn được chương nào"
                    : "Đã hẹn đăng " + scheduled + " chương từ " + start.format(format)
                    + (interval > 0 && scheduled > 1 ? ", mỗi chương cách " + interval + " giờ" : ""));
        }
        if ("on".equals(mode)) parts.add("bật đọc sớm " + earlyChanged + " chương, mở miễn phí sau " + days + " ngày");
        if ("off".equals(mode)) parts.add("tắt đọc sớm " + earlyChanged + " chương");
        String message = String.join("; ", parts) + ".";
        message = Character.toUpperCase(message.charAt(0)) + message.substring(1);
        if (!notScheduled.isEmpty()) message += " Không hẹn giờ: " + String.join(", ", notScheduled) + ".";
        if (!notEarly.isEmpty()) message += " Không bật đọc sớm: " + String.join(", ", notEarly) + ".";
        return message;
    }

    // Hẹn giờ đăng (GA5): chương để nháp, tới giờ ChapterScheduleService tự đăng.
    // Bỏ trống giờ hẹn thì hủy hẹn và giữ trạng thái đã chọn.
    void applySchedule(Chapter chapter, java.time.LocalDateTime scheduledAt) {
        if (scheduledAt == null) {
            chapter.setScheduledAt(null);
            return;
        }
        if (!scheduledAt.isAfter(java.time.LocalDateTime.now())) {
            throw new IllegalArgumentException("Giờ hẹn đăng phải sau thời điểm hiện tại.");
        }
        if (Boolean.TRUE.equals(chapter.getPublished()) && chapter.getId() != null && chapter.getPublishedAt() != null) {
            throw new IllegalArgumentException("Chương đã đăng rồi, không hẹn giờ được. Chọn Bản nháp nếu muốn hẹn lại.");
        }
        chapter.setPublished(false);
        chapter.setScheduledAt(scheduledAt.withSecond(0).withNano(0));
    }

    // Đọc sớm (TT5): ngày tự mở miễn phí; giá mở khóa cố định Chapter.UNLOCK_PRICE xu. Tắt đọc sớm thì xóa giá và ngày.
    // Người đã trả xu vẫn đọc được dù sau này đổi giá hay tắt đọc sớm.
    void applyEarlyAccess(Chapter chapter, Boolean early, java.time.LocalDateTime freeAt) {
        if (!Boolean.TRUE.equals(early)) {
            chapter.setEarlyAccess(false);
            chapter.setCoinPrice(null);
            chapter.setFreeAt(null);
            return;
        }
        if (chapter.getChapterNumber() != null && chapter.getChapterNumber() <= Chapter.FREE_CHAPTERS) {
            throw new IllegalArgumentException(Chapter.FREE_CHAPTERS + " chương đầu của truyện luôn miễn phí, không bật đọc sớm được.");
        }
        if (freeAt == null) {
            throw new IllegalArgumentException("Vui lòng chọn ngày chương mở miễn phí.");
        }
        java.time.LocalDateTime trimmed = freeAt.withSecond(0).withNano(0);
        boolean changed = chapter.getFreeAt() == null || !chapter.getFreeAt().equals(trimmed)
                || !Boolean.TRUE.equals(chapter.getEarlyAccess());
        if (changed && !trimmed.isAfter(java.time.LocalDateTime.now())) {
            throw new IllegalArgumentException("Ngày mở miễn phí phải sau thời điểm hiện tại.");
        }
        chapter.setEarlyAccess(true);
        chapter.setCoinPrice(Chapter.UNLOCK_PRICE);
        chapter.setFreeAt(trimmed);
    }

    public void validateChapterContent(Long storyId, String content, Boolean published) {
        if ("NOVEL".equals(storyService.getStory(storyId).getType()) && Boolean.TRUE.equals(published)
                && (content == null || content.isBlank())) {
            throw new IllegalArgumentException("Vui lòng nhập nội dung chương trước khi xuất bản.");
        }
    }

    // Kiểm tra dữ liệu form trước khi thay đổi bản ghi
    public void validateChapter(Long storyId, String title, Long chapterNumber, Boolean published) {
        if (storyId == null || storyId < 1) {
            throw new IllegalArgumentException("Vui lòng chọn truyện.");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Tên chương không được để trống hoặc chỉ có khoảng trắng.");
        }
        if (title.length() > 200) {
            throw new IllegalArgumentException("Tên chương tối đa 200 ký tự.");
        }
        if (chapterNumber == null || chapterNumber < 1) {
            throw new IllegalArgumentException("Số chương phải là số nguyên từ 1 trở lên.");
        }
        if (published == null) {
            throw new IllegalArgumentException("Vui lòng chọn trạng thái xuất bản.");
        }
        if (storyService.getStory(storyId).getDeletedAt() != null) {
            throw new IllegalArgumentException("Vui lòng chọn truyện chưa bị xóa.");
        }
    }
}
