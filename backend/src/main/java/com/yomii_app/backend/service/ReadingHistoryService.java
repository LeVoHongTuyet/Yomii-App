package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.ReadingHistoryCreationRequest;
import com.yomii_app.backend.dto.request.ReadingHistoryUpdateRequest;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.time.LocalDateTime;

@Service
public class ReadingHistoryService {
    @Autowired
    private ReadingHistoryRepository readingHistoryRepository;

    @Autowired
    private ChapterPageService chapterPageService;

    @Autowired
    private UserService userService;

    @Autowired
    private StoryService storyService;

    @Autowired
    private ChapterService chapterService;

    public ReadingHistory createReadingHistory(ReadingHistoryCreationRequest request){
        validateReadingHistory(request.getUserId(), request.getStoryId(), request.getChapterId(), request.getPageNumber());
        ReadingHistory readingHistory = new ReadingHistory();

        readingHistory.setUser(userService.getUser(request.getUserId()));
        readingHistory.setStory(storyService.getStory(request.getStoryId()));
        readingHistory.setChapter(chapterService.getChapter(request.getChapterId()));
        readingHistory.setPageNumber(request.getPageNumber());

        return readingHistoryRepository.save(readingHistory);
    }

    public List<ReadingHistory> getReadingHistories(){
        return readingHistoryRepository.findByDeletedAtIsNull();
    }

    public ReadingHistory getReadingHistory(Long id){
        return readingHistoryRepository.findById(id).orElseThrow(()->new IllegalArgumentException("Không tìm thấy dữ liệu đã chọn."));
    }

    public ReadingHistory updateReadingHistory(Long readingHistoryId, ReadingHistoryUpdateRequest request){
        validateReadingHistory(request.getUserId(), request.getStoryId(), request.getChapterId(), request.getPageNumber());
        ReadingHistory readingHistory = getReadingHistory(readingHistoryId);

        readingHistory.setUser(userService.getUser(request.getUserId()));
        readingHistory.setStory(storyService.getStory(request.getStoryId()));
        readingHistory.setChapter(chapterService.getChapter(request.getChapterId()));
        readingHistory.setPageNumber(request.getPageNumber());

        return readingHistoryRepository.save(readingHistory);
    }

    public void deleteReadingHistory(Long readingHistoryId){
        ReadingHistory readingHistory = getReadingHistory(readingHistoryId);
        readingHistory.setDeletedAt(LocalDateTime.now());
        readingHistoryRepository.save(readingHistory);
    }
    public List<ReadingHistory> getDeletedReadingHistories() {
        return readingHistoryRepository.findByDeletedAtIsNotNull();
    }

    public void deleteForceReadingHistory(Long readingHistoryId) {
        ReadingHistory readingHistory = getReadingHistory(readingHistoryId);

        if (readingHistory.getDeletedAt() == null) {
            throw new IllegalStateException(
                    "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn"
            );
        }

        readingHistoryRepository.delete(readingHistory);
    }

    public void restoreReadingHistory(Long readingHistoryId) {
        ReadingHistory readingHistory = getReadingHistory(readingHistoryId);
        if (readingHistory.getStory() != null && readingHistory.getStory().getDeletedAt() != null) {
            throw new IllegalStateException("Truyện đang trong thùng rác. Hãy khôi phục truyện trước.");
        }
        if (readingHistory.getUser() != null && readingHistory.getUser().getDeletedAt() != null) {
            throw new IllegalStateException("Người dùng đang trong thùng rác. Hãy khôi phục người dùng trước.");
        }
        if (readingHistory.getChapter() != null && readingHistory.getChapter().getDeletedAt() != null) {
            throw new IllegalStateException("Chương đang trong thùng rác. Hãy khôi phục chương trước.");
        }
        readingHistory.setDeletedAt(null);

        readingHistoryRepository.save(readingHistory);
    }
    // Kiểm tra dữ liệu form trước khi thay đổi bản ghi
    public void validateReadingHistory(String userId, Long storyId, Long chapterId, Integer pageNumber) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("Vui lòng chọn người dùng.");
        }
        if (storyId == null || storyId < 1 || chapterId == null || chapterId < 1) {
            throw new IllegalArgumentException("Vui lòng chọn truyện và chương truyện.");
        }
        if (pageNumber == null || pageNumber < 1) {
            throw new IllegalArgumentException("Số trang phải là số nguyên từ 1 trở lên.");
        }
        if (userService.getUser(userId).getDeletedAt() != null
                || storyService.getStory(storyId).getDeletedAt() != null) {
            throw new IllegalArgumentException("Vui lòng chọn người dùng và truyện chưa bị xóa.");
        }
        var chapter = chapterService.getChapter(chapterId);
        if (chapter.getDeletedAt() != null || chapter.getStory() == null
                || !chapter.getStory().getId().equals(storyId)) {
            throw new IllegalArgumentException("Chương đã chọn không thuộc truyện hoặc đã bị xóa.");
        }
        boolean pageExists = false;
        for (var page : chapterPageService.getChapterPages(chapterId)) {
            if (pageNumber.equals(page.getPageNumber())) {
                pageExists = true;
                break;
            }
        }
        if (!pageExists) {
            throw new IllegalArgumentException("Số trang đã nhập chưa có trong chương này.");
        }
    }
}
