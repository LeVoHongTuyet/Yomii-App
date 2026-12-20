package com.yomii_app.backend.controller;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.yomii_app.backend.dto.request.FavoriteCreationRequest;
import com.yomii_app.backend.dto.request.FavoriteUpdateRequest;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.service.FavoriteService;
import com.yomii_app.backend.service.UserService;
import com.yomii_app.backend.service.StoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

@Controller
public class FavoriteController {
    @Autowired
    private FavoriteService favoriteService;

    @Autowired
    private UserService userService;

    @Autowired
    private StoryService storyService;

    //thêm
    @PostMapping("/admin/favorites")
    public String createFavorite(
            @ModelAttribute("createForm") FavoriteCreationRequest request,
            BindingResult result, @RequestParam(value = "sort", defaultValue = "desc") String sort,
            Model model) {

        if (!result.hasErrors()) {
            try {
                favoriteService.createFavorite(request);
                return listRedirect(sort);
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "createFavorite");
        return getFavorites(sort, model);
    }

    // Lưu thành công thì quay về danh sách với kiểu sắp xếp đang chọn (Q20)
    static String listRedirect(String sort) {
        return "asc".equals(sort) ? "redirect:/admin/favorites?sort=asc" : "redirect:/admin/favorites";
    }

    //mở trang danh sách
    @GetMapping({"/admin/favorites", "/admin/favorites.html"})
    public String getFavorites(
            @RequestParam(value = "sort", defaultValue = "desc") String sort, Model model) {
        if (!model.containsAttribute("createForm")) {
            FavoriteCreationRequest form = new FavoriteCreationRequest();
            model.addAttribute("createForm", form);
        }
        var favorites = favoriteService.getFavorites();
        var stories = storyService.getStories();
        model.addAttribute("favorites", favorites);
        model.addAttribute("users", userService.getUsers());
        model.addAttribute("stories", stories);
        addStoryRanking(model, sort, favorites, stories);
        return "admin/favorites/index";
    }

    //trả dữ liệu 1 bản ghi
    @GetMapping("/favorite/{favoriteId}")
    @ResponseBody
    Favorite getFavorite(@PathVariable("favoriteId") Long favoriteId) {
        return favoriteService.getFavorite(favoriteId);
    }

    //cập nhật
    @PostMapping("/admin/favorites/{favoriteId}/update")
    public String updateFavorite(
            @PathVariable("favoriteId") Long favoriteId,
            @ModelAttribute("editForm") FavoriteUpdateRequest request,
            BindingResult result, @RequestParam(value = "sort", defaultValue = "desc") String sort,
            Model model) {
        model.addAttribute("editId", favoriteId);

        if (!result.hasErrors()) {
            try {
                favoriteService.updateFavorite(favoriteId, request);
                return listRedirect(sort);
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "editFavorite" + favoriteId);
        return getFavorites(sort, model);
    }

    //xóa mềm
    @PostMapping("/admin/favorites/{favoriteId}/delete")
    public String deleteSoftFavorite(@PathVariable("favoriteId") Long favoriteId) {
        favoriteService.deleteFavorite(favoriteId);
        return "redirect:/admin/favorites";
    }

    //xóa vĩnh viễn
    @PostMapping("/admin/favorites/{favoriteId}/force")
    public String deleteForceFavorite(
            @PathVariable("favoriteId") Long favoriteId, RedirectAttributes redirectAttributes) {
        // Bản ghi đã được khôi phục ở tab khác: báo lỗi thay vì trang 500 (Q12)
        try {
            favoriteService.deleteForceFavorite(favoriteId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/favorites-trash";
    }

    //khôi phục
    @PostMapping("/admin/favorites/{favoriteId}/restore")
    public String restoreFavorite(
            @PathVariable("favoriteId") Long favoriteId, RedirectAttributes redirectAttributes) {
        try {
            favoriteService.restoreFavorite(favoriteId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/favorites-trash";
    }

    //thùng rác
    @GetMapping({"/admin/favorites-trash", "/admin/favorites-trash.html"})
    public String getFavoriteTrash(Model model) {
        model.addAttribute("favorites", favoriteService.getDeletedFavorites());
        return "admin/favorites/trash";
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

    // Gom lượt thích theo truyện, sắp theo số lượt tăng hoặc giảm
    private void addStoryRanking(Model model, String sort, java.util.List<Favorite> favorites,
                                 java.util.List<com.yomii_app.backend.entity.Story> stories) {
        var ranked = new java.util.LinkedHashMap<Long, com.yomii_app.backend.entity.Story>();
        stories.forEach(story -> ranked.put(story.getId(), story));
        var counts = new java.util.HashMap<Long, Long>();
        for (Favorite favorite : favorites) {
            var story = favorite.getStory();
            if (story == null) continue;
            // Truyện trong thùng rác vẫn hiện nếu còn lượt thích
            ranked.putIfAbsent(story.getId(), story);
            counts.merge(story.getId(), 1L, Long::sum);
        }
        boolean ascending = "asc".equals(sort);
        java.util.Comparator<com.yomii_app.backend.entity.Story> byCount =
                java.util.Comparator.comparing(story -> counts.getOrDefault(story.getId(), 0L));
        var sorted = new java.util.ArrayList<>(ranked.values());
        sorted.sort((ascending ? byCount : byCount.reversed()).thenComparing(
                story -> story.getTitle() == null ? "" : story.getTitle(), String.CASE_INSENSITIVE_ORDER));
        model.addAttribute("favoriteStories", sorted);
        model.addAttribute("favoriteCounts", counts);
        model.addAttribute("sort", ascending ? "asc" : "desc");
    }
}
