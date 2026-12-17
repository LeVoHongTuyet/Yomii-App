package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.StoryCreationRequest;
import com.yomii_app.backend.dto.request.StoryUpdateRequest;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.service.StoryService;
import com.yomii_app.backend.service.FileUploadService;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.util.Set;

@Controller
public class StoryController {
    @Autowired
    private FileUploadService fileUploadService;

    @Autowired
    private StoryService storyService;

    //thêm
    @PostMapping("/admin/stories")
    public String createStory(
            @ModelAttribute("createForm") StoryCreationRequest request,
            BindingResult result,
            @RequestParam(value = "coverFile", required = false) MultipartFile coverFile,
            Model model, RedirectAttributes redirectAttributes) {

        request.setCoverImage(null);
        model.addAttribute("createViewCount", result.getFieldValue("viewCount"));
        if (result.hasErrors()) {
            model.addAttribute("formError", getBindingError(result));
            model.addAttribute("openModal", "createStory");
            model.addAttribute("chooseCoverAgain", coverFile != null && !coverFile.isEmpty());
            return getStories(model);
        }
        String newCover = null;
        try {
            storyService.validateStory(request.getTitle(), request.getAuthorName(), request.getDescription(),
                    request.getStatus(), request.getPublished(), request.getViewCount());
            storyService.validateStoryFormat(request.getType(), request.getHasChapters(), request.getContent(), request.getPublished());
            storyService.validateCategories(request.getCategoryIds(), Set.of());
            if (coverFile != null && !coverFile.isEmpty()) {
                newCover = fileUploadService.saveImage(coverFile, "covers");
                request.setCoverImage(newCover);
            }
            Story story = storyService.createStory(request);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo truyện “" + story.getTitle() + "”.");
            if (story.getHasChapters()) {
                redirectAttributes.addFlashAttribute("openModal", "createChapter");
            }
            // Truyện 1 tập cũng sang trang đọc để nhập nội dung hoặc tải ảnh
            return "redirect:/admin/chapters?storyId=" + story.getId();
        } catch (IllegalArgumentException e) {
            if (newCover != null) {
                fileUploadService.deleteImage(newCover);
            }
            model.addAttribute("formError", e.getMessage());
            model.addAttribute("openModal", "createStory");
            model.addAttribute("chooseCoverAgain", coverFile != null && !coverFile.isEmpty());
            return getStories(model);
        }
    }

    //search: nhận từ khóa từ ô tìm kiếm tên truyện.
    @GetMapping({"/admin/stories", "/admin/stories.html"})
    public String searchStories(@RequestParam(value = "keyword", defaultValue = "") String keyword,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "category", defaultValue = "") String category,
            @RequestParam(value = "format", defaultValue = "") String format,
            @RequestParam(value = "status", defaultValue = "") String status,
            @RequestParam(value = "published", defaultValue = "") String published, Model model) {
        model.addAttribute("keyword", keyword.strip());
        model.addAttribute("filterCategory", category);
        model.addAttribute("filterFormat", format);
        model.addAttribute("filterStatus", status);
        model.addAttribute("filterPublished", published);
        Long categoryId = category.matches("\\d{1,18}") ? Long.valueOf(category) : null;
        Boolean publishedValue = published.isEmpty() ? null : Boolean.valueOf(published);
        boolean filtered = categoryId != null || !format.isEmpty() || !status.isEmpty() || publishedValue != null;
        var storyPage = filtered
                ? storyService.filterStoryPage(keyword.strip(), categoryId, format, status, publishedValue, page)
                : storyService.getStoryPage(keyword.strip(), page);
        model.addAttribute("storyPage", storyPage);
        model.addAttribute("stories", storyPage.getContent());
        return getStories(model);
    }

    public String getStories(Model model) {
        if (!model.containsAttribute("createForm")) {
            StoryCreationRequest form = new StoryCreationRequest();
            form.setStatus("Đang cập nhật");
            form.setPublished(false);
            form.setViewCount(0L);
            model.addAttribute("createForm", form);
        }
        //search: chỉ lọc khi có từ khóa; form lỗi vẫn dùng danh sách đầy đủ.
        String keyword = (String) model.asMap().getOrDefault("keyword", "");
        if (!model.containsAttribute("stories")) {
            model.addAttribute("stories", keyword.isBlank() ? storyService.getStories() : storyService.searchStories(keyword));
        }
        model.addAttribute("categories", storyService.getSelectableCategories());
        // Dữ liệu đi kèm từng truyện, hiện trong hộp xác nhận xóa
        @SuppressWarnings("unchecked")
        var stories = (java.util.List<com.yomii_app.backend.entity.Story>) model.getAttribute("stories");
        model.addAttribute("deleteCounts", stories.stream().collect(java.util.stream.Collectors.toMap(item -> item.getId(), item -> storyService.countStoryData(item, "active"))));

        return "admin/stories/index";
    }

    //trả dữ liệu 1 bản ghi
    @GetMapping("/story/{storyId}")
    @ResponseBody
    Story getStory(@PathVariable("storyId") Long storyId) {
        return storyService.getStory(storyId);
    }

    //cập nhật
    @PostMapping("/admin/stories/{storyId}/update")
    public String updateStory(
            @PathVariable("storyId") Long storyId,
            @ModelAttribute("editForm") StoryUpdateRequest request,
            BindingResult result,
            @RequestParam(value = "coverFile", required = false) MultipartFile coverFile,
            Model model, RedirectAttributes redirectAttributes) {

        model.addAttribute("editStoryId", storyId);
        model.addAttribute("editViewCount", result.getFieldValue("viewCount"));
        if (result.hasErrors()) {
            model.addAttribute("formError", getBindingError(result));
            model.addAttribute("openModal", "editStory" + storyId);
            model.addAttribute("chooseCoverAgain", coverFile != null && !coverFile.isEmpty());
            return getStories(model);
        }
        // Không chọn ảnh mới thì giữ ảnh hiện tại
        request.setCoverImage(storyService.getStory(storyId).getCoverImage());
        String newCover = null;
        try {
            storyService.validateStory(request.getTitle(), request.getAuthorName(), request.getDescription(),
                    request.getStatus(), request.getPublished(), request.getViewCount());
            storyService.validateStoryFormat(request.getType(), request.getHasChapters(), request.getContent(), request.getPublished());
            storyService.validateStoryFormatChange(storyId, request.getType(), request.getHasChapters());
            storyService.validateCategories(request.getCategoryIds(), storyService.getStory(storyId).getCategoryIds());
            if (coverFile != null && !coverFile.isEmpty()) {
                newCover = fileUploadService.saveImage(coverFile, "covers");
                request.setCoverImage(newCover);
            }
            storyService.updateStory(storyId, request);
            redirectAttributes.addFlashAttribute("successMessage", "Đã lưu thay đổi truyện.");
        } catch (IllegalArgumentException e) {
            if (newCover != null) {
                fileUploadService.deleteImage(newCover);
            }
            model.addAttribute("formError", e.getMessage());
            model.addAttribute("openModal", "editStory" + storyId);
            model.addAttribute("chooseCoverAgain", coverFile != null && !coverFile.isEmpty());
            return getStories(model);
        }

        return "redirect:/admin/stories";
    }

    // Lỗi chuyển kiểu dữ liệu được đưa về form thay vì hiện trang lỗi
    private String getBindingError(BindingResult result) {
        if (result.hasFieldErrors("categoryIds")) {
            return "Thể loại đã chọn không hợp lệ. Vui lòng chọn lại.";
        }
        if (result.hasFieldErrors("viewCount")) {
            return "Lượt xem phải là số nguyên từ 0 trở lên.";
        }
        if (result.hasFieldErrors("hasChapters") || result.hasFieldErrors("type")) {
            return "Vui lòng chọn loại truyện và cách chia chương hợp lệ.";
        }
        if (result.hasFieldErrors("published")) {
            return "Vui lòng chọn Đã đăng hoặc Bản nháp.";
        }
        return "Thông tin nhập chưa hợp lệ. Vui lòng kiểm tra lại.";
    }

    //xóa mềm
    @PostMapping("/admin/stories/{storyId}/delete")
    public String deleteSoftStory(@PathVariable("storyId") Long storyId) {
        storyService.deleteStory(storyId);
        return "redirect:/admin/stories";
    }

    //xóa vĩnh viễn
    @PostMapping("/admin/stories/{storyId}/force")
    public String deleteForceStory(
            @PathVariable("storyId") Long storyId, RedirectAttributes redirectAttributes) {

        try {
            storyService.deleteForceStory(storyId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }

        return "redirect:/admin/stories-trash";
    }

    //khôi phục
    @PostMapping("/admin/stories/{storyId}/restore")
    public String restoreStory(
            @PathVariable("storyId") Long storyId, RedirectAttributes redirectAttributes) {
        try {
            storyService.restoreStory(storyId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/stories-trash";
    }

    //thùng rác
    @GetMapping({"/admin/stories-trash", "/admin/stories-trash.html"})
    public String getStoryTrash(Model model) {
        var stories = storyService.getDeletedStories();
        model.addAttribute("stories", stories);
        // Dữ liệu quay về khi khôi phục và dữ liệu mất khi xóa vĩnh viễn
        model.addAttribute("restoreCounts", stories.stream().collect(java.util.stream.Collectors.toMap(item -> item.getId(), item -> storyService.countStoryData(item, "restore"))));
        model.addAttribute("forceCounts", stories.stream().collect(java.util.stream.Collectors.toMap(item -> item.getId(), item -> storyService.countStoryData(item, "all"))));
        return "admin/stories/trash";
    }
}
