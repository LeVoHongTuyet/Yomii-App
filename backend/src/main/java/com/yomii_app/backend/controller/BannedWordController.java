package com.yomii_app.backend.controller;

import com.yomii_app.backend.community.CommentFilter;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

// GA14: danh sách từ cấm trong bình luận
@Controller
public class BannedWordController {
    private final CommentFilter filter;

    public BannedWordController(CommentFilter filter) {
        this.filter = filter;
    }

    @GetMapping({"/admin/banned-words", "/admin/banned-words.html"})
    public String list(Model model) {
        model.addAttribute("words", filter.words());
        return "admin/banned-words";
    }

    @PostMapping("/admin/banned-words")
    public String add(@RequestParam(required = false) String word, Principal principal, RedirectAttributes redirect) {
        try {
            int added = filter.add(word, principal == null ? null : principal.getName());
            redirect.addFlashAttribute("successMessage", added == 0 ? "Các từ này đã có trong danh sách." : "Đã thêm " + added + " từ cấm.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/banned-words";
    }

    @PostMapping("/admin/banned-words/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            filter.remove(id);
            redirect.addFlashAttribute("successMessage", "Đã bỏ từ cấm.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/banned-words";
    }
}
