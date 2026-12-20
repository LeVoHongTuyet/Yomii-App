package com.yomii_app.backend.service;

import com.yomii_app.backend.exception.ResourceNotFoundException;

import com.yomii_app.backend.dto.request.ChapterPageCreationRequest;
import com.yomii_app.backend.dto.request.ChapterPageUpdateRequest;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.repository.ChapterPageRepository;
import com.yomii_app.backend.repository.ChapterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ChapterPageService {
    @Autowired
    private ChapterPageRepository chapterPageRepository;

    @Autowired
    private ChapterRepository chapterRepository;

    @Autowired
    private FileUploadService fileUploadService;

    // Thêm cả đợt ảnh theo đúng thứ tự người dùng đã chọn
    @Transactional
    public List<ChapterPage> createChapterPages(Long storyId, Long chapterId, List<MultipartFile> pageFiles) {
        if (storyId == null || chapterId == null) {
            throw new IllegalArgumentException("Vui lòng chọn truyện và chương truyện.");
        }
        Chapter chapter = chapterRepository.findByIdForUpdate(chapterId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chương truyện."));
        checkChapter(chapter);
        if (!chapter.getStory().getId().equals(storyId)) {
            throw new IllegalArgumentException("Chương đã chọn không thuộc truyện này.");
        }
        if (pageFiles == null || pageFiles.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ảnh.");
        }
        if (pageFiles.size() > 50) {
            throw new IllegalArgumentException("Mỗi lần chỉ tải tối đa 50 ảnh.");
        }

        // Kiểm tra TẤT CẢ ảnh trước khi lưu bất kỳ file nào
        long totalSize = 0;
        for (int i = 0; i < pageFiles.size(); i++) {
            MultipartFile file = pageFiles.get(i);
            String name = file == null ? "Ảnh " + (i + 1) : file.getOriginalFilename();
            try {
                fileUploadService.validateImage(file);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(name + ": " + e.getMessage());
            }
            totalSize = totalSize + file.getSize();
        }
        if (totalSize > 100L * 1024 * 1024) {
            throw new IllegalArgumentException("Tổng dung lượng mỗi lần tải không được quá 100 MB.");
        }
        int lastPageNumber = renumberPages(chapterId);
        if (lastPageNumber > Integer.MAX_VALUE - pageFiles.size()) {
            throw new IllegalArgumentException("Chương có quá nhiều trang.");
        }

        List<ChapterPage> pages = new ArrayList<>();
        List<String> savedImages = new ArrayList<>();
        try {
            for (MultipartFile file : pageFiles) {
                String imageUrl = fileUploadService.saveImage(file, "pages");
                savedImages.add(imageUrl);
                ChapterPage page = new ChapterPage();
                page.setChapter(chapter);
                page.setImageUrl(imageUrl);
                lastPageNumber = lastPageNumber + 1;
                page.setPageNumber(lastPageNumber);
                pages.add(page);
            }
            // Lưu chung một giao dịch: có lỗi thì không thêm trang nào
            return chapterPageRepository.saveAllAndFlush(pages);
        } catch (RuntimeException e) {
            for (String imageUrl : savedImages) {
                try {
                    fileUploadService.deleteImage(imageUrl);
                } catch (RuntimeException cleanupError) {
                    e.addSuppressed(cleanupError);
                }
            }
            throw new IllegalStateException("Không lưu được đợt ảnh. Chưa có trang nào được thêm.", e);
        }
    }

    // Giữ hàm cũ cho code đang dùng, số trang cũng được tính tự động
    @Transactional
    public ChapterPage createChapterPage(ChapterPageCreationRequest request) {
        Chapter chapter = chapterRepository.findByIdForUpdate(request.getChapterId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chương truyện."));
        checkChapter(chapter);
        ChapterPage page = new ChapterPage();
        page.setChapter(chapter);
        page.setImageUrl(request.getImageUrl());
        page.setPageNumber(renumberPages(chapter.getId()) + 1);
        return chapterPageRepository.save(page);
    }

    public List<ChapterPage> getChapterPages() {
        return chapterPageRepository.findByDeletedAtIsNullOrderByChapter_IdAscPageNumberAsc();
    }

    // Số trang đang dùng của từng chương, đếm trong DB thay vì tải mọi trang
    public java.util.Map<Long, Long> countPagesByChapter() {
        java.util.Map<Long, Long> counts = new java.util.LinkedHashMap<>();
        chapterPageRepository.countActiveByChapter().forEach(row -> counts.put((Long) row[0], (Long) row[1]));
        return counts;
    }

    public List<ChapterPage> getChapterPages(Long chapterId) {
        return chapterPageRepository.findByChapter_IdAndDeletedAtIsNullOrderByPageNumberAsc(chapterId);
    }

    public ChapterPage getChapterPage(Long id) {
        return chapterPageRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy trang truyện."));
    }

    public int getNextPageNumber(Long chapterId) {
        return Math.toIntExact(chapterPageRepository.countByChapter_IdAndDeletedAtIsNull(chapterId)) + 1;
    }

    // Form sửa chỉ thay ảnh, không đổi chương hoặc nhập số trang thủ công
    @Transactional
    public ChapterPage updateChapterPage(Long chapterPageId, ChapterPageUpdateRequest request) {
        checkChapter(lockChapterOfPage(chapterPageId));
        ChapterPage page = getChapterPage(chapterPageId);
        if (page.getDeletedAt() != null) {
            throw new IllegalArgumentException("Hãy khôi phục trang trước khi sửa.");
        }
        String oldImage = page.getImageUrl();
        if (request.getImageUrl() != null && !request.getImageUrl().isBlank()) {
            page.setImageUrl(request.getImageUrl());
        }
        ChapterPage saved = chapterPageRepository.saveAndFlush(page);
        if (oldImage != null && !oldImage.equals(saved.getImageUrl())) {
            deleteUnusedImageAfterCommit(oldImage);
        }
        return saved;
    }

    // Đổi vị trí với trang liền trước hoặc liền sau trong cùng chương
    @Transactional
    public void moveChapterPage(Long pageId, String direction) {
        Chapter chapter = lockChapterOfPage(pageId);
        checkChapter(chapter);
        if (!"up".equals(direction) && !"down".equals(direction)) {
            throw new IllegalArgumentException("Hướng di chuyển không hợp lệ.");
        }
        renumberPages(chapter.getId());
        List<ChapterPage> pages = getChapterPages(chapter.getId());
        int index = -1;
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).getId().equals(pageId)) {
                index = i;
                break;
            }
        }
        if (index == -1) {
            throw new IllegalArgumentException("Trang không còn trong danh sách này.");
        }
        int otherIndex = "up".equals(direction) ? index - 1 : index + 1;
        if (otherIndex < 0 || otherIndex >= pages.size()) {
            return;
        }
        ChapterPage page = pages.get(index);
        ChapterPage otherPage = pages.get(otherIndex);
        Integer number = page.getPageNumber();
        page.setPageNumber(otherPage.getPageNumber());
        otherPage.setPageNumber(number);
        chapterPageRepository.saveAllAndFlush(List.of(page, otherPage));
    }

    @Transactional
    public void deleteChapterPage(Long chapterPageId) {
        lockChapterOfPage(chapterPageId);
        ChapterPage page = getChapterPage(chapterPageId);
        page.setDeletedAt(LocalDateTime.now());
        chapterPageRepository.save(page);
        renumberPages(page.getChapter().getId());
    }

    public List<ChapterPage> getDeletedChapterPages() {
        return chapterPageRepository.findByDeletedAtIsNotNull();
    }

    @Transactional
    public void deleteForceChapterPage(Long chapterPageId) {
        lockChapterOfPage(chapterPageId);
        ChapterPage page = getChapterPage(chapterPageId);
        if (page.getDeletedAt() == null) {
            throw new IllegalStateException("Cần chuyển vào thùng rác trước khi xóa vĩnh viễn");
        }
        chapterPageRepository.delete(page);
        chapterPageRepository.flush();
        deleteUnusedImageAfterCommit(page.getImageUrl());
    }

    // Chỉ xóa file sau khi giao dịch thành công và không còn trang nào dùng ảnh đó
    private void deleteUnusedImageAfterCommit(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith("/uploads/pages/")
                || chapterPageRepository.countByImageUrl(imageUrl) > 0) {
            return;
        }
        fileUploadService.deleteImageAfterCommit(imageUrl);
    }

    @Transactional
    public void restoreChapterPage(Long chapterPageId) {
        checkChapter(lockChapterOfPage(chapterPageId));
        ChapterPage page = getChapterPage(chapterPageId);
        if (page.getDeletedAt() == null) {
            return;
        }
        // Trang khôi phục nằm cuối danh sách hiện tại, không chiếm số của ảnh mới
        page.setPageNumber(renumberPages(page.getChapter().getId()) + 1);
        page.setDeletedAt(null);
        chapterPageRepository.save(page);
    }

    // Số trang là thứ tự đọc: luôn liền nhau từ 1 đến số trang đang sử dụng
    private int renumberPages(Long chapterId) {
        List<ChapterPage> pages = getChapterPages(chapterId);
        List<ChapterPage> changedPages = new ArrayList<>();
        for (int i = 0; i < pages.size(); i++) {
            ChapterPage page = pages.get(i);
            int number = i + 1;
            if (!Integer.valueOf(number).equals(page.getPageNumber())) {
                page.setPageNumber(number);
                changedPages.add(page);
            }
        }
        if (!changedPages.isEmpty()) {
            chapterPageRepository.saveAll(changedPages);
        }
        return pages.size();
    }

    private Chapter lockChapterOfPage(Long pageId) {
        Long chapterId = chapterPageRepository.findChapterId(pageId);
        if (chapterId == null) {
            throw new ResourceNotFoundException("Không tìm thấy trang truyện hoặc chương truyện.");
        }
        return chapterRepository.findByIdForUpdate(chapterId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chương truyện."));
    }

    private void checkChapter(Chapter chapter) {
        if (chapter.getStory() != null && !"COMIC".equals(chapter.getStory().getType())) {
            throw new IllegalArgumentException("Truyện chữ dùng nội dung chữ, không tải trang ảnh.");
        }
        if (chapter.getDeletedAt() != null || chapter.getStory() == null
                || chapter.getStory().getDeletedAt() != null) {
            throw new IllegalArgumentException("Hãy chọn truyện và chương chưa bị xóa.");
        }
    }
}
