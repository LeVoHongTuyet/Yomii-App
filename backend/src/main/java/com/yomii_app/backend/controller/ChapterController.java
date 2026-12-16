package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.ChapterCreationRequest;
import com.yomii_app.backend.dto.request.ChapterUpdateRequest;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.service.ChapterService;
import com.yomii_app.backend.service.StoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ChapterController {
    @Autowired
    private ChapterService chapterService;

    @Autowired
    private StoryService storyService;

    //thêm
    @PostMapping("/admin/chapters")
    public String createChapter(
            @ModelAttribute("createForm") ChapterCreationRequest request,
            BindingResult result, Model model,
            @RequestParam(value = "returnStoryId", required = false) Long returnStoryId,
            RedirectAttributes redirectAttributes) {
        model.addAttribute("returnStoryId", returnStoryId);
        model.addAttribute("createChapterNumber", result.getFieldValue("chapterNumber"));
        if (!result.hasErrors()) {
            try {
                chapterService.createChapter(request);
                redirectAttributes.addFlashAttribute("successMessage", "Đã lưu chương truyện.");
                return chapterListRedirect(returnStoryId);
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "createChapter");
        return getChapters(validStoryContext(returnStoryId), model);
    }

    //mở trang danh sách
    @GetMapping({"/admin/chapters", "/admin/chapters.html"})
    public String getChapters(@RequestParam(value = "storyId", required = false) Long storyId, Model model) {
        if (!model.containsAttribute("createForm")) {
            ChapterCreationRequest form = new ChapterCreationRequest();
            form.setPublished(false);
            form.setStoryId(storyId);
            model.addAttribute("createForm", form);
        }
        model.addAttribute("returnStoryId", storyId);
        model.addAttribute("selectedStory", storyId == null ? null : storyService.getStory(storyId));
        model.addAttribute("chapters", storyId == null ? chapterService.getChapters() : chapterService.getChapters(storyId));
        model.addAttribute("stories", storyService.getStories().stream()
                .filter(story -> story.getHasChapters()).toList());
        return "admin/chapters/index";
    }

    //trả dữ liệu 1 bản ghi
    @GetMapping("/chapter/{chapterId}")
    @ResponseBody
    Chapter getChapter(@PathVariable("chapterId") Long chapterId) {
        return chapterService.getChapter(chapterId);
    }

    //cập nhật
    @PostMapping("/admin/chapters/{chapterId}/update")
    public String updateChapter(
            @PathVariable("chapterId") Long chapterId,
            @ModelAttribute("editForm") ChapterUpdateRequest request,
            BindingResult result, Model model,
            @RequestParam(value = "returnStoryId", required = false) Long returnStoryId,
            RedirectAttributes redirectAttributes) {
        model.addAttribute("returnStoryId", returnStoryId);
        model.addAttribute("editId", chapterId);
        model.addAttribute("editChapterNumber", result.getFieldValue("chapterNumber"));
        if (!result.hasErrors()) {
            try {
                chapterService.updateChapter(chapterId, request);
                redirectAttributes.addFlashAttribute("successMessage", "Đã lưu thay đổi chương truyện.");
                return chapterListRedirect(returnStoryId);
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "editChapter" + chapterId);
        return getChapters(validStoryContext(returnStoryId), model);
    }

    //xóa mềm
    @PostMapping("/admin/chapters/{chapterId}/delete")
    public String deleteSoftChapter(@PathVariable("chapterId") Long chapterId,
            @RequestParam(value = "returnStoryId", required = false) Long returnStoryId,
            RedirectAttributes redirectAttributes) {
        chapterService.deleteChapter(chapterId);
        redirectAttributes.addFlashAttribute("successMessage", "Đã chuyển chương vào thùng rác.");
        return chapterListRedirect(returnStoryId);
    }

    //xóa vĩnh viễn
    @PostMapping("/admin/chapters/{chapterId}/force")
    public String deleteForceChapter(
            @PathVariable("chapterId") Long chapterId) {

        chapterService.deleteForceChapter(chapterId);

        return "redirect:/admin/chapters-trash";
    }

    //khôi phục
    @PostMapping("/admin/chapters/{chapterId}/restore")
    public String restoreChapter(
            @PathVariable("chapterId") Long chapterId, RedirectAttributes redirectAttributes) {
        try {
            chapterService.restoreChapter(chapterId);
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }

        return "redirect:/admin/chapters-trash";
    }

    //thùng rác
    @GetMapping({"/admin/chapters-trash", "/admin/chapters-trash.html"})
    public String getChapterTrash(Model model) {
        model.addAttribute("chapters", chapterService.getDeletedChapters());
        return "admin/chapters/trash";
    }
    private Long validStoryContext(Long storyId) {
        return storyId != null && storyService.getStories().stream()
                .anyMatch(story -> story.getId().equals(storyId) && story.getHasChapters()) ? storyId : null;
    }

    private String chapterListRedirect(Long storyId) {
        Long context = validStoryContext(storyId);
        return "redirect:/admin/chapters" + (context == null ? "" : "?storyId=" + context);
    }

    private String getBindingError(BindingResult result) {
        if (result.hasFieldErrors("chapterNumber")) {
            return "Số chương phải là số nguyên từ 1 trở lên.";
        }
        if (result.hasFieldErrors("pageNumber")) {
            return "Số trang phải là số nguyên từ 1 trở lên.";
        }
        if (result.hasFieldErrors("dob")) {
            return "Ngày sinh không hợp lệ. Vui lòng chọn ngày hợp lệ.";
        }
        if (result.hasFieldErrors("status") || result.hasFieldErrors("published")) {
            return "Vui lòng chọn trạng thái hợp lệ.";
        }
        return "Vui lòng chọn dữ liệu hợp lệ trong danh sách.";
    }
}
