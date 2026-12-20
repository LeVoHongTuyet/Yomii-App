package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.ChapterPageUpdateRequest;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.service.ChapterPageService;
import com.yomii_app.backend.service.ChapterService;
import com.yomii_app.backend.service.StoryService;
import com.yomii_app.backend.service.FileUploadService;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Arrays;

@Controller
public class ChapterPageController {
    @Autowired
    private FileUploadService fileUploadService;
    @Autowired
    private ChapterPageService chapterPageService;
    @Autowired
    private ChapterService chapterService;
    @Autowired
    private StoryService storyService;

    // Thêm nhiều ảnh, service tự đánh số theo thứ tự file gửi lên
    @PostMapping("/admin/pages")
    public String createChapterPages(
            @RequestParam(value = "storyId", required = false) String storyValue,
            @RequestParam(value = "chapterId", required = false) String chapterValue,
            @RequestParam(value = "pageFiles", required = false) MultipartFile[] pageFiles,
            Model model) {
        Long chapterId = null;
        model.addAttribute("formStoryId", storyValue);
        model.addAttribute("formChapterId", chapterValue);
        try {
            Long storyId = parseSelection(storyValue, "truyện");
            chapterId = parseSelection(chapterValue, "chương truyện");
            chapterPageService.createChapterPages(storyId, chapterId,
                    pageFiles == null ? null : Arrays.asList(pageFiles));
        } catch (IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("formError", e.getMessage());
            model.addAttribute("openModal", "createChapterPage");
            return getChapterPages(null, model);
        }
        return "redirect:/admin/pages?chapterId=" + chapterId;
    }

    @GetMapping({"/admin/pages", "/admin/pages.html"})
    public String getChapterPages(
            @RequestParam(value = "chapterId", required = false) Long chapterId, Model model) {
        Chapter selectedChapter = null;
        if (chapterId != null) {
            try {
                selectedChapter = chapterService.getChapter(chapterId);
                if (selectedChapter.getDeletedAt() != null || selectedChapter.getStory() == null
                        || selectedChapter.getStory().getDeletedAt() != null) {
                    selectedChapter = null;
                    model.addAttribute("error", "Chương hoặc truyện đã nằm trong thùng rác.");
                }
            } catch (IllegalArgumentException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        model.addAttribute("selectedChapter", selectedChapter);
        model.addAttribute("selectedStory", selectedChapter == null ? null : selectedChapter.getStory());
        // Chưa chọn chương: chỉ cần số ảnh của từng chương, không tải ảnh nào (và không dựng modal cho từng ảnh).
        // Đã chọn chương: tải đủ ảnh của chương đó vì nút đổi thứ tự cần cả danh sách.
        var pages = selectedChapter == null ? java.util.List.<ChapterPage>of()
                : chapterPageService.getChapterPages(chapterId);
        model.addAttribute("pages", pages);
        // Số ảnh của từng chương, dùng cho màn hình chọn chương
        model.addAttribute("pageCounts", selectedChapter == null ? chapterPageService.countPagesByChapter()
                : java.util.Map.of(chapterId, (long) pages.size()));
        model.addAttribute("nextPageNumber", selectedChapter == null ? null
                : chapterPageService.getNextPageNumber(chapterId));
        model.addAttribute("stories", storyService.getStories().stream()
                .filter(story -> "COMIC".equals(story.getType())).toList());
        // Chỉ lấy chương truyện tranh từ DB, không tải nội dung chữ của mọi chương truyện chữ
        model.addAttribute("chapters", chapterService.getComicChapters());
        return "admin/pages/index";
    }

    @GetMapping("/chapterPage/{chapterPageId}")
    @ResponseBody
    ChapterPage getChapterPage(@PathVariable("chapterPageId") Long chapterPageId) {
        return chapterPageService.getChapterPage(chapterPageId);
    }

    // Sửa chỉ thay ảnh, giữ nguyên chương và thứ tự
    @PostMapping("/admin/pages/{chapterPageId}/update")
    public String updateChapterPage(
            @PathVariable("chapterPageId") Long chapterPageId,
            @ModelAttribute("editForm") ChapterPageUpdateRequest request,
            BindingResult result,
            @RequestParam(value = "pageFile", required = false) MultipartFile pageFile,
            Model model) {
        ChapterPage page = chapterPageService.getChapterPage(chapterPageId);
        Long chapterId = page.getChapter().getId();
        request.setImageUrl(page.getImageUrl());
        if (result.hasErrors()) {
            model.addAttribute("formError", "Thông tin trang truyện không hợp lệ.");
            model.addAttribute("openModal", "editChapterPage" + chapterPageId);
            return getChapterPages(chapterId, model);
        }
        String newImage = null;
        try {
            if (pageFile != null && !pageFile.isEmpty()) {
                newImage = fileUploadService.saveImage(pageFile, "pages");
                request.setImageUrl(newImage);
            }
            chapterPageService.updateChapterPage(chapterPageId, request);
        } catch (IllegalArgumentException | IllegalStateException e) {
            // Không lưu được trang thì bỏ file vừa tải lên
            if (newImage != null) {
                fileUploadService.deleteImage(newImage);
            }
            model.addAttribute("formError", e.getMessage());
            model.addAttribute("openModal", "editChapterPage" + chapterPageId);
            return getChapterPages(chapterId, model);
        }
        return "redirect:/admin/pages?chapterId=" + chapterId;
    }

    @PostMapping("/admin/pages/{pageId}/move")
    public String moveChapterPage(@PathVariable("pageId") Long pageId,
                                  @RequestParam("direction") String direction, Model model) {
        Long chapterId = chapterPageService.getChapterPage(pageId).getChapter().getId();
        try {
            chapterPageService.moveChapterPage(pageId, direction);
        } catch (IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("error", e.getMessage());
            return getChapterPages(chapterId, model);
        }
        return "redirect:/admin/pages?chapterId=" + chapterId;
    }

    @PostMapping("/admin/pages/{chapterPageId}/delete")
    public String deleteSoftChapterPage(@PathVariable("chapterPageId") Long chapterPageId) {
        Long chapterId = chapterPageService.getChapterPage(chapterPageId).getChapter().getId();
        chapterPageService.deleteChapterPage(chapterPageId);
        return "redirect:/admin/pages?chapterId=" + chapterId;
    }

    @PostMapping("/admin/pages/{chapterPageId}/force")
    public String deleteForceChapterPage(@PathVariable("chapterPageId") Long chapterPageId,
                                         RedirectAttributes redirectAttributes) {
        // Trang đã được khôi phục ở tab khác: báo lỗi thay vì trang 500 (Q12)
        try {
            chapterPageService.deleteForceChapterPage(chapterPageId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/pages-trash";
    }

    @PostMapping("/admin/pages/{chapterPageId}/restore")
    public String restoreChapterPage(@PathVariable("chapterPageId") Long chapterPageId,
                                     RedirectAttributes redirectAttributes) {
        try {
            chapterPageService.restoreChapterPage(chapterPageId);
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/pages-trash";
    }

    @GetMapping({"/admin/pages-trash", "/admin/pages-trash.html"})
    public String getChapterPageTrash(Model model) {
        model.addAttribute("pages", chapterPageService.getDeletedChapterPages());
        return "admin/pages/trash";
    }
    private Long parseSelection(String value, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            long id = Long.parseLong(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Vui lòng chọn " + label + " hợp lệ.");
        }
        throw new IllegalArgumentException("Vui lòng chọn " + label + " hợp lệ.");
    }
}
