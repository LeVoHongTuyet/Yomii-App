package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.UserUpdateRequest;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class UserController {
    // Tên vai trò hiện trong trang quản trị (GA7)
    public static final java.util.Map<String, String> ROLE_NAMES = new java.util.LinkedHashMap<>(java.util.Map.of());
    static {
        ROLE_NAMES.put(User.USER, "Người đọc");
        ROLE_NAMES.put(User.MODERATOR, "Kiểm duyệt viên");
        ROLE_NAMES.put(User.EDITOR, "Biên tập viên");
        ROLE_NAMES.put(User.ADMIN, "Quản trị viên");
    }

    @Autowired
    private UserService userService;

    //mở trang danh sách
    @GetMapping({"/admin/users", "/admin/users.html"})
    public String getUsers(Model model) {
        model.addAttribute("today", java.time.LocalDate.now());
        model.addAttribute("users", userService.getUsers());
        model.addAttribute("roleNames", ROLE_NAMES);

        return "admin/users/index";
    }

    //trả dữ liệu 1 bản ghi
    @GetMapping("/users/{userId}")
    @ResponseBody
    User getUser(@PathVariable("userId") String userId) {
        return userService.getUser(userId);
    }

    //cập nhật
    @PostMapping("/admin/users/{userId}/update")
    public String updateUser(
            @PathVariable("userId") String userId,
            @ModelAttribute("editForm") UserUpdateRequest request,
            BindingResult result, Model model) {
        model.addAttribute("editId", userId);
        model.addAttribute("editDob", result.getFieldValue("dob"));
        if (!result.hasErrors()) {
            try {
                userService.updateUser(userId, request);
                return "redirect:/admin/users";
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("passwordAgain", request.getPassword() != null && !request.getPassword().isEmpty());
        request.setPassword(null);
        model.addAttribute("openModal", "editUser" + userId);
        return getUsers(model);
    }

    // Khóa tài khoản (GA3): duration là số ngày, "forever" = khóa vĩnh viễn
    @PostMapping("/admin/users/{userId}/lock")
    public String lockUser(@PathVariable("userId") String userId, @RequestParam("duration") String duration,
                           @RequestParam(value = "reason", required = false) String reason,
                           java.security.Principal principal, RedirectAttributes redirect) {
        try {
            Integer days = "forever".equals(duration) ? null : Integer.valueOf(duration);
            User user = userService.lockUser(userId, days, reason, principal.getName());
            redirect.addFlashAttribute("successMessage", "Đã khóa " + user.getUsername()
                    + (days == null ? " vĩnh viễn." : " trong " + days + " ngày."));
        } catch (NumberFormatException e) {
            redirect.addFlashAttribute("formError", "Thời hạn khóa không hợp lệ.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/admin/users/{userId}/unlock")
    public String unlockUser(@PathVariable("userId") String userId, RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("successMessage", "Đã mở khóa " + userService.unlockUser(userId).getUsername() + ".");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    // Đổi vai trò (GA7)
    @PostMapping("/admin/users/{userId}/role")
    public String changeRole(@PathVariable("userId") String userId, @RequestParam("role") String role,
                             java.security.Principal principal, RedirectAttributes redirect) {
        try {
            User user = userService.changeRole(userId, role, principal.getName());
            redirect.addFlashAttribute("successMessage", "Đã đổi vai trò của " + user.getUsername() + ".");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    //xóa mềm
    @PostMapping("/admin/users/{userId}/delete")
    public String deleteSoftUser(@PathVariable("userId") String userId,
            java.security.Principal principal, RedirectAttributes redirectAttributes) {
        // Không cho tự xóa để luôn còn ít nhất admin đang thao tác
        if (principal != null && principal.getName().equalsIgnoreCase(userService.getUser(userId).getUsername())) {
            redirectAttributes.addFlashAttribute("formError", "Không thể xóa tài khoản đang đăng nhập.");
            return "redirect:/admin/users";
        }
        userService.deleteUser(userId);
        return "redirect:/admin/users";
    }

    //xóa vĩnh viễn
    @PostMapping("/admin/users/{userId}/force")
    public String deleteForceUser(
            @PathVariable("userId") String userId, RedirectAttributes redirectAttributes) {

        try {
            userService.deleteForceUser(userId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }

        return "redirect:/admin/users-trash";
    }

    //khôi phục
    @PostMapping("/admin/users/{userId}/restore")
    public String restoreUser(
            @PathVariable("userId") String userId) {

        userService.restoreUser(userId);

        return "redirect:/admin/users-trash";
    }

    //thùng rác
    @GetMapping({"/admin/users-trash", "/admin/users-trash.html"})
    public String getUserTrash(Model model) {
        model.addAttribute("users", userService.getDeletedUsers());
        return "admin/users/trash";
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
