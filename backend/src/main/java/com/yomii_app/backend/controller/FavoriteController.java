package com.yomii_app.backend.controller;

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
            BindingResult result, Model model) {

        if (!result.hasErrors()) {
            try {
                favoriteService.createFavorite(request);
                return "redirect:/admin/favorites";
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "createFavorite");
        return getFavorites(model);
    }

    //mở trang danh sách
    @GetMapping({"/admin/favorites", "/admin/favorites.html"})
    public String getFavorites(Model model) {
        if (!model.containsAttribute("createForm")) {
            FavoriteCreationRequest form = new FavoriteCreationRequest();
            model.addAttribute("createForm", form);
        }
        model.addAttribute("favorites", favoriteService.getFavorites());
        model.addAttribute("users", userService.getUsers());
        model.addAttribute("stories", storyService.getStories());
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
            BindingResult result, Model model) {
        model.addAttribute("editId", favoriteId);

        if (!result.hasErrors()) {
            try {
                favoriteService.updateFavorite(favoriteId, request);
                return "redirect:/admin/favorites";
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "editFavorite" + favoriteId);
        return getFavorites(model);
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
            @PathVariable("favoriteId") Long favoriteId) {

        favoriteService.deleteForceFavorite(favoriteId);

        return "redirect:/admin/favorites-trash";
    }

    //khôi phục
    @PostMapping("/admin/favorites/{favoriteId}/restore")
    public String restoreFavorite(
            @PathVariable("favoriteId") Long favoriteId) {

        favoriteService.restoreFavorite(favoriteId);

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
}
