package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.ReadingHistoryCreationRequest;
import com.yomii_app.backend.dto.request.ReadingHistoryUpdateRequest;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ReadingHistoryService {
    @Autowired
    private ReadingHistoryRepository readingHistoryRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private StoryService storyService;

    @Autowired
    private ChapterService chapterService;

    public ReadingHistory createReadingHistory(ReadingHistoryCreationRequest request){
        ReadingHistory readingHistory = new ReadingHistory();

        readingHistory.setUser(userService.getUser(request.getUserId()));
        readingHistory.setStory(storyService.getStory(request.getStoryId()));
        readingHistory.setChapter(chapterService.getChapter(request.getChapterId()));
        readingHistory.setPageNumber(request.getPageNumber());

        return readingHistoryRepository.save(readingHistory);
    }

    public List<ReadingHistory> getReadingHistories(){
        return readingHistoryRepository.findAll();
    }

    public ReadingHistory getReadingHistory(Long id){
        return readingHistoryRepository.findById(id).orElseThrow(()->new RuntimeException("ReadingHistory not found"));
    }

    public ReadingHistory updateReadingHistory(Long readingHistoryId, ReadingHistoryUpdateRequest request){
        ReadingHistory readingHistory = getReadingHistory(readingHistoryId);

        readingHistory.setUser(userService.getUser(request.getUserId()));
        readingHistory.setStory(storyService.getStory(request.getStoryId()));
        readingHistory.setChapter(chapterService.getChapter(request.getChapterId()));
        readingHistory.setPageNumber(request.getPageNumber());

        return readingHistoryRepository.save(readingHistory);
    }

    public void deleteReadingHistory(Long readingHistoryId){
        readingHistoryRepository.deleteById(readingHistoryId);
    }
}
