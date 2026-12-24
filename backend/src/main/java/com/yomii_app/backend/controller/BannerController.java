package com.yomii_app.backend.controller;

import com.yomii_app.backend.entity.Banner;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.BannerRepository;
import com.yomii_app.backend.service.FileUploadService;
import com.yomii_app.backend.service.StoryService;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

// Banner trang chủ (GA8): chọn truyện nổi bật, ảnh ngang riêng và thứ tự hiện ở đầu Trang chủ của app
@Controller
public class BannerController {
    private final BannerRepository banners;
    private final StoryService stories;
    private final FileUploadService files;

    public BannerController(BannerRepository banners, StoryService stories, FileUploadService files) {
        this.banners = banners;
        this.stories = stories;
        this.files = files;
    }

    @GetMapping({"/admin/banners", "/admin/banners.html"})
    public String list(Model model) {
        var list = banners.listForAdmin();
        model.addAttribute("banners", list);
        model.addAttribute("stories", stories.getStories().stream()
                .filter(s -> s.getDeletedAt() == null).toList());
        model.addAttribute("nextOrder", list.stream().mapToInt(Banner::getSortOrder).max().orElse(0) + 1);
        return "admin/banners/index";
    }

    @PostMapping("/admin/banners")
    @Transactional
    public String create(@RequestParam(required = false) Long storyId, @RequestParam(defaultValue = "0") Integer sortOrder,
                         @RequestParam(defaultValue = "false") boolean active,
                         @RequestParam(required = false) MultipartFile imageFile, RedirectAttributes redirect) {
        try {
            if (storyId == null) throw new IllegalArgumentException("Vui lòng chọn truyện.");
            Story story = stories.getStory(storyId);
            if (story.getDeletedAt() != null) throw new IllegalArgumentException("Truyện đã nằm trong thùng rác.");
            Banner banner = new Banner();
            banner.setStory(story);
            banner.setSortOrder(checkOrder(sortOrder));
            banner.setActive(active);
            if (imageFile != null && !imageFile.isEmpty()) banner.setImageUrl(files.saveImage(imageFile, "banners"));
            banners.save(banner);
            redirect.addFlashAttribute("successMessage", "Đã thêm banner \"" + story.getTitle() + "\"."
                    + (Boolean.TRUE.equals(story.getPublished()) ? "" : " Truyện đang là bản nháp nên app chưa hiện banner này."));
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/banners";
    }

    @PostMapping("/admin/banners/{id}/update")
    @Transactional
    public String update(@PathVariable Long id, @RequestParam(defaultValue = "0") Integer sortOrder,
                         @RequestParam(defaultValue = "false") boolean active,
                         @RequestParam(defaultValue = "false") boolean removeImage,
                         @RequestParam(required = false) MultipartFile imageFile, RedirectAttributes redirect) {
        Banner banner = banners.findById(id).orElse(null);
        if (banner == null) {
            redirect.addFlashAttribute("formError", "Không tìm thấy banner.");
            return "redirect:/admin/banners";
        }
        try {
            banner.setSortOrder(checkOrder(sortOrder));
            banner.setActive(active);
            String old = banner.getImageUrl();
            if (imageFile != null && !imageFile.isEmpty()) {
                banner.setImageUrl(files.saveImage(imageFile, "banners"));
            } else if (removeImage) {
                banner.setImageUrl(null);
            }
            if (old != null && !old.equals(banner.getImageUrl())) files.deleteImageAfterCommit(old);
            redirect.addFlashAttribute("successMessage", "Đã lưu banner \"" + banner.getStory().getTitle() + "\".");
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/banners";
    }

    @PostMapping("/admin/banners/{id}/delete")
    @Transactional
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        Banner banner = banners.findById(id).orElse(null);
        if (banner == null) {
            redirect.addFlashAttribute("formError", "Không tìm thấy banner.");
        } else {
            if (banner.getImageUrl() != null) files.deleteImageAfterCommit(banner.getImageUrl());
            banners.delete(banner);
            redirect.addFlashAttribute("successMessage", "Đã xóa banner \"" + banner.getStory().getTitle() + "\".");
        }
        return "redirect:/admin/banners";
    }

    private static int checkOrder(Integer order) {
        if (order == null || order < 0 || order > 999) throw new IllegalArgumentException("Thứ tự từ 0 đến 999.");
        return order;
    }
}
