package com.yomii_app.backend.controller;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.yomii_app.backend.dto.request.CommentUpdateRequest;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.service.CommentService;
import com.yomii_app.backend.service.UserService;
import com.yomii_app.backend.service.StoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

@Controller
public class CommentController {
    @Autowired
    private CommentService commentService;

    @Autowired
    private UserService userService;

    @Autowired
    private StoryService storyService;

    //mở trang danh sách
    @GetMapping({"/admin/comments", "/admin/comments.html"})
    public String getComments(Model model) {
        var comments = commentService.getComments();
        model.addAttribute("comments", comments);
        model.addAttribute("flaggedCount", comments.stream()
                .filter(c -> Boolean.TRUE.equals(c.getFlagged()) && !Boolean.TRUE.equals(c.getStatus())).count());
        model.addAttribute("users", userService.getUsers());
        model.addAttribute("stories", storyService.getStories());
        return "admin/comments/index";
    }

    //trả dữ liệu 1 bản ghi
    @GetMapping("/comment/{commentId}")
    @ResponseBody
    Comment getComment(@PathVariable("commentId") Long commentId) {
        return commentService.getComment(commentId);
    }

    //cập nhật
    @PostMapping("/admin/comments/{commentId}/update")
    public String updateComment(
            @PathVariable("commentId") Long commentId,
            @ModelAttribute("editForm") CommentUpdateRequest request,
            BindingResult result, Model model) {
        model.addAttribute("editId", commentId);

        if (!result.hasErrors()) {
            try {
                commentService.updateComment(commentId, request);
                return "redirect:/admin/comments";
            } catch (IllegalArgumentException | IllegalStateException e) {
                model.addAttribute("formError", e.getMessage());
            }
        } else {
            model.addAttribute("formError", getBindingError(result));
        }
        model.addAttribute("openModal", "editComment" + commentId);
        return getComments(model);
    }

    // GA14: duyệt bình luận bị ẩn tự động vì có từ cấm
    @PostMapping("/admin/comments/{commentId}/approve")
    public String approveComment(@PathVariable("commentId") Long commentId, RedirectAttributes redirectAttributes) {
        try {
            commentService.approveComment(commentId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã duyệt, bình luận hiện lại.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/comments";
    }

    //xóa mềm
    @PostMapping("/admin/comments/{commentId}/delete")
    public String deleteSoftComment(@PathVariable("commentId") Long commentId) {
        commentService.deleteComment(commentId);
        return "redirect:/admin/comments";
    }

    //xóa vĩnh viễn
    @PostMapping("/admin/comments/{commentId}/force")
    public String deleteForceComment(
            @PathVariable("commentId") Long commentId, RedirectAttributes redirectAttributes) {
        // Bản ghi đã được khôi phục ở tab khác: báo lỗi thay vì trang 500 (Q12)
        try {
            commentService.deleteForceComment(commentId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/comments-trash";
    }

    //khôi phục
    @PostMapping("/admin/comments/{commentId}/restore")
    public String restoreComment(
            @PathVariable("commentId") Long commentId, RedirectAttributes redirectAttributes) {
        try {
            commentService.restoreComment(commentId);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/comments-trash";
    }

    //thùng rác
    @GetMapping({"/admin/comments-trash", "/admin/comments-trash.html"})
    public String getCommentTrash(Model model) {
        model.addAttribute("comments", commentService.getDeletedComments());
        return "admin/comments/trash";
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
