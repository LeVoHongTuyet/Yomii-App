package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.ChapterPageCreationRequest;
import com.yomii_app.backend.dto.request.ChapterPageUpdateRequest;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.service.ChapterPageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/chapterPage")
public class ChapterPageController {
    @Autowired
    private ChapterPageService chapterPageService;

    @PostMapping
    ChapterPage createChapterPage(@RequestBody ChapterPageCreationRequest request){
        return chapterPageService.createChapterPage(request);
    }

    @GetMapping
    List<ChapterPage> getChapterPages(){
        return chapterPageService.getChapterPages();
    }

    @GetMapping("/{chapterPageId}")
    ChapterPage getChapterPage(@PathVariable("chapterPageId") Long chapterPageId){
        return chapterPageService.getChapterPage(chapterPageId);
    }

    @PutMapping("/{chapterPageId}")
    ChapterPage updateChapterPage(@PathVariable Long chapterPageId, @RequestBody ChapterPageUpdateRequest request){
        return chapterPageService.updateChapterPage(chapterPageId,request);
    }

    @DeleteMapping("/{chapterPageId}")
    String deleteChapterPage(@PathVariable Long chapterPageId){
        chapterPageService.deleteChapterPage(chapterPageId);
        return "ChapterPage has been deleted";
    }
}
