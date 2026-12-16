package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.ChapterCreationRequest;
import com.yomii_app.backend.dto.request.ChapterUpdateRequest;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.ChapterPageRepository;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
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

    @Transactional
    public Chapter createChapter(ChapterCreationRequest request){
        validateChapter(request.getStoryId(), request.getTitle(), request.getChapterNumber(), request.getPublished());
        if (!storyService.getStory(request.getStoryId()).getHasChapters()) {
            throw new IllegalArgumentException("Truyện 1 tập chỉ có một nội dung, không thêm chương được.");
        }
        validateChapterContent(request.getStoryId(), request.getContent(), request.getPublished());
        validateUniqueChapterNumber(request.getStoryId(), request.getChapterNumber(), null);
        Chapter chapter = new Chapter();

        chapter.setContent("NOVEL".equals(storyService.getStory(request.getStoryId()).getType()) ? request.getContent() : null);
        chapter.setStory(storyService.getStory(request.getStoryId()));
        chapter.setTitle(request.getTitle().strip());
        chapter.setChapterNumber(request.getChapterNumber());
        chapter.setPublished(request.getPublished());

        return chapterRepository.save(chapter);
    }

    public List<Chapter> getChapters(){
        return chapterRepository.findByDeletedAtIsNull();
    }

    public List<Chapter> getChapters(Long storyId) {
        return chapterRepository.findByStory_IdAndDeletedAtIsNullOrderByChapterNumberAsc(storyId);
    }

    public Chapter getChapter(Long id){
        return chapterRepository.findById(id).orElseThrow(()->new IllegalArgumentException("Không tìm thấy chương truyện."));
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
        }
        validateChapter(request.getStoryId(), request.getTitle(), request.getChapterNumber(), request.getPublished());
        validateChapterContent(request.getStoryId(), request.getContent(), request.getPublished());
        validateUniqueChapterNumber(request.getStoryId(), request.getChapterNumber(), chapterId);
        Chapter chapter = getChapter(chapterId);
        if (chapter.getStory() != null && !chapter.getStory().getType().equals(storyService.getStory(request.getStoryId()).getType())) {
            throw new IllegalArgumentException("Không thể chuyển chương giữa truyện tranh và truyện chữ.");
        }

        chapter.setContent("NOVEL".equals(storyService.getStory(request.getStoryId()).getType()) ? request.getContent() : null);
        chapter.setStory(storyService.getStory(request.getStoryId()));
        chapter.setTitle(request.getTitle().strip());
        chapter.setChapterNumber(request.getChapterNumber());
        chapter.setPublished(request.getPublished());

        return chapterRepository.save(chapter);
    }

    public void deleteChapter(Long chapterId){
        Chapter chapter = getChapter(chapterId);
        if (chapter.getStory() != null && !chapter.getStory().getHasChapters()) {
            throw new IllegalStateException("Đây là nội dung của truyện 1 tập. Hãy xóa truyện thay vì xóa chương.");
        }
        chapter.setDeletedAt(LocalDateTime.now());
        chapterRepository.save(chapter);
    }
    public List<Chapter> getDeletedChapters() {
        return chapterRepository.findByDeletedAtIsNotNull();
    }

    public void deleteForceChapter(Long chapterId) {
        Chapter chapter = getChapter(chapterId);

        if (chapter.getDeletedAt() == null) {
            throw new IllegalStateException(
                    "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn"
            );
        }

        // Không xóa lan: báo rõ dữ liệu còn tham chiếu (tính cả trong thùng rác)
        List<String> references = new ArrayList<>();
        if (chapterPageRepository.existsByChapter_Id(chapterId)) references.add("trang truyện");
        if (readingHistoryRepository.existsByChapter_Id(chapterId)) references.add("lịch sử đọc");
        if (!references.isEmpty()) {
            throw new IllegalStateException("Chương vẫn còn " + String.join(", ", references)
                    + " (kể cả trong thùng rác). Vui lòng xóa vĩnh viễn các dữ liệu này trước.");
        }

        chapterRepository.delete(chapter);
    }

    @Transactional
    public void restoreChapter(Long chapterId) {
        Chapter chapter = getChapter(chapterId);

        validateUniqueChapterNumber(chapter.getStory().getId(), chapter.getChapterNumber(), chapterId);
        chapter.setDeletedAt(null);

        chapterRepository.save(chapter);
    }
    private void validateUniqueChapterNumber(Long storyId, Long number, Long excludedId) {
        if (storyId == null || storyId < 1 || number == null || number < 1) {
            throw new IllegalArgumentException("Vui lòng chọn truyện và số chương từ 1 trở lên.");
        }
        storyRepository.findByIdForChapterUpdate(storyId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy truyện."));
        boolean duplicate = excludedId == null
                ? chapterRepository.existsByStory_IdAndChapterNumber(storyId, number)
                : chapterRepository.existsByStory_IdAndChapterNumberAndIdNot(storyId, number, excludedId);
        if (duplicate) {
            throw new IllegalArgumentException("Truyện này đã có chương " + number
                    + " (kể cả trong thùng rác). Vui lòng chọn số chương khác.");
        }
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
