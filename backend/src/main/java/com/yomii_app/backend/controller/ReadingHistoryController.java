package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.ReadingHistoryCreationRequest;
import com.yomii_app.backend.dto.request.ReadingHistoryUpdateRequest;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.service.ReadingHistoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/readingHistory")
public class ReadingHistoryController {
    @Autowired
    private ReadingHistoryService readingHistoryService;

    @PostMapping
    ReadingHistory createReadingHistory(@RequestBody ReadingHistoryCreationRequest request){
        return readingHistoryService.createReadingHistory(request);
    }

    @GetMapping
    List<ReadingHistory> getReadingHistories(){
        return readingHistoryService.getReadingHistories();
    }

    @GetMapping("/{readingHistoryId}")
    ReadingHistory getReadingHistory(@PathVariable("readingHistoryId") Long readingHistoryId){
        return readingHistoryService.getReadingHistory(readingHistoryId);
    }

    @PutMapping("/{readingHistoryId}")
    ReadingHistory updateReadingHistory(@PathVariable Long readingHistoryId, @RequestBody ReadingHistoryUpdateRequest request){
        return readingHistoryService.updateReadingHistory(readingHistoryId,request);
    }

    @DeleteMapping("/{readingHistoryId}")
    String deleteReadingHistory(@PathVariable Long readingHistoryId){
        readingHistoryService.deleteReadingHistory(readingHistoryId);
        return "ReadingHistory has been deleted";
    }
}
