package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.CategoryCreationRequest;
import com.yomii_app.backend.dto.request.CategoryUpdateRequest;
import com.yomii_app.backend.dto.request.UserUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.service.CategoryService;
import com.yomii_app.backend.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
public class CategoryController {
    @Autowired
    private CategoryService categoryService;

    //thêm
    @PostMapping("/admin/categories")
    public String createCategory(
            @ModelAttribute("createForm") CategoryCreationRequest request,
            BindingResult result, Model model) {

        if (!result.hasErrors()) {
            try {
                categoryService.createCategory(request);
                return "redirect:/admin/categories";
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "createModal");
        return getCategories(model);
    }

    //mở tranh danh sách thể loại
    @GetMapping({"/admin/categories", "/admin/categories.html"})
    public String getCategories(Model model) {
        if (!model.containsAttribute("createForm")) {
            CategoryCreationRequest form = new CategoryCreationRequest();
            form.setStatus(true);
            model.addAttribute("createForm", form);
        }
        model.addAttribute("categories", categoryService.getCategories());
        model.addAttribute("storyCounts", categoryService.countStoriesPerCategory());
        return "admin/categories/index";
    }

    //trả dữ liệu 1 thể loại
    @GetMapping("/category/{categoryId}")
    @ResponseBody
    Category getCategory(@PathVariable("categoryId") Long categoryId) {
        return categoryService.getCategory(categoryId);
    }

    //cập nhật
    @PostMapping("/admin/categories/{categoryId}/update")
    public String updateCategory(
            @PathVariable("categoryId") Long categoryId,
            @ModelAttribute("editForm") CategoryUpdateRequest request,
            BindingResult result, Model model) {
        model.addAttribute("editId", categoryId);

        if (!result.hasErrors()) {
            try {
                categoryService.updateCategory(categoryId, request);
                return "redirect:/admin/categories";
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "editCategory" + categoryId);
        return getCategories(model);
    }

    //xóa mềm
    @PostMapping("/admin/categories/{categoryId}/delete")
    public String deleteSoftCategory(@PathVariable("categoryId") Long categoryId, RedirectAttributes redirectAttributes) {
        try {
            categoryService.deleteCategory(categoryId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/categories";
    }

    @PostMapping("/admin/categories/{categoryId}/force")
    public String deleteForceCategory(
            @PathVariable("categoryId") Long categoryId, RedirectAttributes redirectAttributes) {
        try {
            categoryService.deleteForceCategory(categoryId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }

        return "redirect:/admin/categories-trash";
    }

    //khôi phục
    @PostMapping("/admin/categories/{categoryId}/restore")
    public String restoreCategory(
            @PathVariable("categoryId") Long categoryId) {

        categoryService.restoreCategory(categoryId);

        return "redirect:/admin/categories-trash";
    }


    //thùng rác
    @GetMapping({
            "/admin/categories-trash",
            "/admin/categories-trash.html"
    })
    public String getCategoriesTrash(Model model) {
        model.addAttribute("categories", categoryService.getDeletedCategories()
        );
        return "admin/categories/trash";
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
