package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.ChapterCreationRequest;
import com.yomii_app.backend.dto.request.ChapterUpdateRequest;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.service.ChapterService;
import com.yomii_app.backend.service.StoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ChapterController {

    @Autowired
    private com.yomii_app.backend.service.ChapterWithPagesService chapterWithPagesService;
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
            RedirectAttributes redirectAttributes,
            @RequestParam(value = "pageFiles", required = false) MultipartFile[] pageFiles) {
        model.addAttribute("returnStoryId", returnStoryId);
        model.addAttribute("createChapterNumber", result.getFieldValue("chapterNumber"));
        if (!result.hasErrors()) {
            try {
                // Không chọn ảnh thì trình duyệt vẫn gửi một file rỗng
                var images = pageFiles == null ? java.util.List.<MultipartFile>of() : java.util.Arrays.stream(pageFiles)
                        .filter(file -> !file.isEmpty()).toList();
                if (images.isEmpty()) {
                    chapterService.createChapter(request);
                    boolean empty = request.getContent() == null || request.getContent().isBlank();
                    redirectAttributes.addFlashAttribute("successMessage",
                            (empty ? "Đã lưu chương truyện, chưa có ảnh hay nội dung nào." : "Đã lưu chương truyện.") + reopenNote(request));
                } else {
                    chapterWithPagesService.create(request, images);
                    redirectAttributes.addFlashAttribute("successMessage",
                            "Đã lưu chương truyện và " + images.size() + " ảnh." + reopenNote(request));
                }
                return chapterListRedirect(returnStoryId);
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "createChapter");
        return getChapters(validStoryContext(returnStoryId), 0, model);
    }

    private static String reopenNote(ChapterCreationRequest request) {
        return Boolean.TRUE.equals(request.getConfirmCompleted()) && Boolean.TRUE.equals(request.getReopenStory())
                ? " Truyện đã chuyển về Đang cập nhật." : "";
    }

    //mở trang danh sách
    @GetMapping({"/admin/chapters", "/admin/chapters.html"})
    public String getChapters(@RequestParam(value = "storyId", required = false) Long storyId,
                              @RequestParam(value = "page", defaultValue = "0") int page, Model model) {
        Story selectedStory = null;
        if (storyId != null) {
            try {
                selectedStory = storyService.getStory(storyId);
                if (selectedStory.getDeletedAt() != null) {
                    selectedStory = null;
                    model.addAttribute("formError", "Truyện đã nằm trong thùng rác.");
                }
            } catch (IllegalArgumentException e) {
                model.addAttribute("formError", e.getMessage());
            }
            if (selectedStory == null) {
                storyId = null;
            }
        }
        var nextNumbers = chapterService.nextChapterNumbers();
        model.addAttribute("nextNumbers", nextNumbers);
        if (!model.containsAttribute("createForm")) {
            if (storyId != null) model.addAttribute("createChapterNumber", nextNumbers.getOrDefault(storyId, 1L));
            ChapterCreationRequest form = new ChapterCreationRequest();
            form.setPublished(false);
            form.setStoryId(storyId);
            model.addAttribute("createForm", form);
        }
        model.addAttribute("returnStoryId", storyId);
        model.addAttribute("selectedStory", selectedStory);
        // Chưa chọn truyện: chỉ cần số chương của từng truyện, không tải chương nào.
        // Đã chọn truyện: tải từng trang ADMIN_PAGE_SIZE chương, kèm modal xem/sửa/xóa của trang đó.
        var chapterPaging = storyId == null ? null : chapterService.getChapterPage(storyId, page);
        var chapters = chapterPaging == null ? java.util.List.<com.yomii_app.backend.entity.Chapter>of()
                : chapterPaging.getContent();
        model.addAttribute("chapterPaging", chapterPaging);
        model.addAttribute("chapters", chapters);
        model.addAttribute("deleteCounts", chapters.stream().collect(java.util.stream.Collectors.toMap(item -> item.getId(), item -> chapterService.countChapterData(item, "active"))));
        // Số chương của từng truyện, dùng cho màn hình chọn truyện
        model.addAttribute("chapterCounts", storyId == null ? chapterService.countChaptersByStory() : java.util.Map.of());
        model.addAttribute("stories", storyService.getStories().stream()
                .toList());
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
        // Mở lại đúng truyện và đúng trang có chương đang sửa để modal sửa vẫn có trên trang
        Long context = validStoryContext(returnStoryId);
        if (context == null) {
            var chapter = chapterService.getChapter(chapterId);
            context = chapter.getStory() == null ? null : validStoryContext(chapter.getStory().getId());
        }
        return getChapters(context, chapterService.pageOfChapter(chapterId), model);
    }

    // GA22: lên lịch đăng và bật/tắt đọc sớm cho nhiều chương cùng lúc
    @PostMapping("/admin/chapters/schedule")
    public String bulkSchedule(@RequestParam(value = "storyId", required = false) Long storyId,
                               @RequestParam(value = "chapterIds", required = false) java.util.List<Long> chapterIds,
                               @RequestParam(value = "startAt", required = false)
                               @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime startAt,
                               @RequestParam(value = "intervalHours", required = false) Integer intervalHours,
                               @RequestParam(value = "early", required = false) String early,
                               @RequestParam(value = "freeDays", required = false) Integer freeDays,
                               @RequestParam(value = "page", defaultValue = "0") int page,
                               RedirectAttributes redirectAttributes) {
        try {
            redirectAttributes.addFlashAttribute("successMessage",
                    chapterService.bulkSchedule(storyId, chapterIds, startAt, intervalHours, early, freeDays));
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        if (storyId == null) return "redirect:/admin/chapters";
        return "redirect:/admin/chapters?storyId=" + storyId + (page > 0 ? "&page=" + page : "");
    }

    //xóa mềm
    @PostMapping("/admin/chapters/{chapterId}/delete")
    public String deleteSoftChapter(@PathVariable("chapterId") Long chapterId,
            @RequestParam(value = "returnStoryId", required = false) Long returnStoryId,
            RedirectAttributes redirectAttributes) {
        try {
            chapterService.deleteChapter(chapterId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã chuyển chương vào thùng rác.");
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return chapterListRedirect(returnStoryId);
    }

    //xóa vĩnh viễn
    @PostMapping("/admin/chapters/{chapterId}/force")
    public String deleteForceChapter(
            @PathVariable("chapterId") Long chapterId, RedirectAttributes redirectAttributes) {

        try {
            chapterService.deleteForceChapter(chapterId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }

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
        var chapters = chapterService.getDeletedChapters();
        model.addAttribute("chapters", chapters);
        model.addAttribute("restoreCounts", chapters.stream().collect(java.util.stream.Collectors.toMap(item -> item.getId(), item -> chapterService.countChapterData(item, "restore"))));
        model.addAttribute("forceCounts", chapters.stream().collect(java.util.stream.Collectors.toMap(item -> item.getId(), item -> chapterService.countChapterData(item, "all"))));
        return "admin/chapters/trash";
    }
    private Long validStoryContext(Long storyId) {
        return storyId != null && storyService.getStories().stream()
                .anyMatch(story -> story.getId().equals(storyId)) ? storyId : null;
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
