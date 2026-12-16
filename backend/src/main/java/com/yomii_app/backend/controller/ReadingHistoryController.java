package com.yomii_app.backend.controller;

import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.service.ReadingHistoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class ReadingHistoryController {
    @Autowired
    private ReadingHistoryService readingHistoryService;

    //mở trang danh sách
    @GetMapping({"/admin/reading-histories", "/admin/reading-histories.html"})
    public String getReadingHistories(Model model) {
        model.addAttribute("readingHistories", readingHistoryService.getReadingHistories());
        return "admin/reading-histories/index";
    }

    //trả dữ liệu 1 bản ghi
    @GetMapping("/readingHistory/{readingHistoryId}")
    @ResponseBody
    ReadingHistory getReadingHistory(@PathVariable("readingHistoryId") Long readingHistoryId) {
        return readingHistoryService.getReadingHistory(readingHistoryId);
    }

    //xóa mềm
    @PostMapping("/admin/reading-histories/{readingHistoryId}/delete")
    public String deleteSoftReadingHistory(@PathVariable("readingHistoryId") Long readingHistoryId) {
        readingHistoryService.deleteReadingHistory(readingHistoryId);
        return "redirect:/admin/reading-histories";
    }

    //xóa vĩnh viễn
    @PostMapping("/admin/reading-histories/{readingHistoryId}/force")
    public String deleteForceReadingHistory(
            @PathVariable("readingHistoryId") Long readingHistoryId) {

        readingHistoryService.deleteForceReadingHistory(readingHistoryId);

        return "redirect:/admin/reading-histories-trash";
    }

    //khôi phục
    @PostMapping("/admin/reading-histories/{readingHistoryId}/restore")
    public String restoreReadingHistory(
            @PathVariable("readingHistoryId") Long readingHistoryId) {

        readingHistoryService.restoreReadingHistory(readingHistoryId);

        return "redirect:/admin/reading-histories-trash";
    }

    //thùng rác
    @GetMapping({"/admin/reading-histories-trash", "/admin/reading-histories-trash.html"})
    public String getReadingHistoryTrash(Model model) {
        model.addAttribute("readingHistories", readingHistoryService.getDeletedReadingHistories());
        return "admin/reading-histories/trash";
    }
}
