package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.ChapterCreationRequest;
import com.yomii_app.backend.dto.request.ChapterUpdateRequest;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.repository.ChapterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ChapterService {
    @Autowired
    private ChapterRepository chapterRepository;

    @Autowired
    private StoryService storyService;

    public Chapter createChapter(ChapterCreationRequest request){
        Chapter chapter = new Chapter();

        chapter.setStory(storyService.getStory(request.getStoryId()));
        chapter.setTitle(request.getTitle());
        chapter.setChapterNumber(request.getChapterNumber());
        chapter.setPublished(request.getPublished());

        return chapterRepository.save(chapter);
    }

    public List<Chapter> getChapters(){
        return chapterRepository.findAll();
    }

    public Chapter getChapter(Long id){
        return chapterRepository.findById(id).orElseThrow(()->new RuntimeException("Chapter not found"));
    }

    public Chapter updateChapter(Long chapterId, ChapterUpdateRequest request){
        Chapter chapter = getChapter(chapterId);

        chapter.setStory(storyService.getStory(request.getStoryId()));
        chapter.setTitle(request.getTitle());
        chapter.setChapterNumber(request.getChapterNumber());
        chapter.setPublished(request.getPublished());

        return chapterRepository.save(chapter);
    }

    public void deleteChapter(Long chapterId){
        chapterRepository.deleteById(chapterId);
    }
}
