package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.ChapterPageCreationRequest;
import com.yomii_app.backend.dto.request.ChapterPageUpdateRequest;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.repository.ChapterPageRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ChapterPageService {
    @Autowired
    private ChapterPageRepository chapterPageRepository;

    @Autowired
    private ChapterService chapterService;

    public ChapterPage createChapterPage(ChapterPageCreationRequest request){
        ChapterPage chapterPage = new ChapterPage();

        chapterPage.setChapter(chapterService.getChapter(request.getChapterId()));
        chapterPage.setImageUrl(request.getImageUrl());
        chapterPage.setPageNumber(request.getPageNumber());

        return chapterPageRepository.save(chapterPage);
    }

    public List<ChapterPage> getChapterPages(){
        return chapterPageRepository.findAll();
    }

    public ChapterPage getChapterPage(Long id){
        return chapterPageRepository.findById(id).orElseThrow(()->new RuntimeException("ChapterPage not found"));
    }

    public ChapterPage updateChapterPage(Long chapterPageId, ChapterPageUpdateRequest request){
        ChapterPage chapterPage = getChapterPage(chapterPageId);

        chapterPage.setChapter(chapterService.getChapter(request.getChapterId()));
        chapterPage.setImageUrl(request.getImageUrl());
        chapterPage.setPageNumber(request.getPageNumber());

        return chapterPageRepository.save(chapterPage);
    }

    public void deleteChapterPage(Long chapterPageId){
        chapterPageRepository.deleteById(chapterPageId);
    }
}
