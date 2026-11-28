package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.ChapterCreationRequest;
import com.yomii_app.backend.dto.request.ChapterUpdateRequest;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.service.ChapterService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/chapter")
public class ChapterController {
    @Autowired
    private ChapterService chapterService;

    @PostMapping
    Chapter createChapter(@RequestBody ChapterCreationRequest request){
        return chapterService.createChapter(request);
    }

    @GetMapping
    List<Chapter> getChapters(){
        return chapterService.getChapters();
    }

    @GetMapping("/{chapterId}")
    Chapter getChapter(@PathVariable("chapterId") Long chapterId){
        return chapterService.getChapter(chapterId);
    }

    @PutMapping("/{chapterId}")
    Chapter updateChapter(@PathVariable Long chapterId, @RequestBody ChapterUpdateRequest request){
        return chapterService.updateChapter(chapterId,request);
    }

    @DeleteMapping("/{chapterId}")
    String deleteChapter(@PathVariable Long chapterId){
        chapterService.deleteChapter(chapterId);
        return "Chapter has been deleted";
    }
}
