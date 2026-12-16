package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.ChapterCreationRequest;
import com.yomii_app.backend.entity.Chapter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

// Tạo chương kèm ảnh trong một giao dịch: ảnh lỗi thì không tạo chương
@Service
public class ChapterWithPagesService {
    private final ChapterService chapterService;
    private final ChapterPageService chapterPageService;

    public ChapterWithPagesService(ChapterService chapterService, ChapterPageService chapterPageService) {
        this.chapterService = chapterService;
        this.chapterPageService = chapterPageService;
    }

    @Transactional
    public Chapter create(ChapterCreationRequest request, List<MultipartFile> pageFiles) {
        Chapter chapter = chapterService.createChapter(request);
        chapterPageService.createChapterPages(request.getStoryId(), chapter.getId(), pageFiles);
        return chapter;
    }
}
