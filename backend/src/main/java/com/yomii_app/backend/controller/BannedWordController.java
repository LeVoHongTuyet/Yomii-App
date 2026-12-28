package com.yomii_app.backend.controller;

import com.yomii_app.backend.ai.AiCommentModerator;
import com.yomii_app.backend.ai.GeminiClient;
import com.yomii_app.backend.community.CommentFilter;
import com.yomii_app.backend.payment.CoinSettings;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

// GA14: danh sách từ cấm trong bình luận
@Controller
public class BannedWordController {
    private final CommentFilter filter;
    private final AiCommentModerator moderator;
    private final GeminiClient gemini;
    private final CoinSettings settings;

    public BannedWordController(CommentFilter filter, AiCommentModerator moderator, GeminiClient gemini, CoinSettings settings) {
        this.filter = filter;
        this.moderator = moderator;
        this.gemini = gemini;
        this.settings = settings;
    }

    @GetMapping({"/admin/banned-words", "/admin/banned-words.html"})
    public String list(Model model) {
        model.addAttribute("words", filter.words());
        model.addAttribute("aiReady", gemini.enabled());
        model.addAttribute("aiOn", settings.aiModeration());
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

    // AA1: bật/tắt kiểm duyệt bình luận bằng AI
    @PostMapping("/admin/banned-words/ai")
    public String toggleAi(@RequestParam(defaultValue = "false") boolean on, RedirectAttributes redirect) {
        settings.saveAiModeration(on);
        redirect.addFlashAttribute("successMessage", on ? "Đã bật kiểm duyệt bằng AI." : "Đã tắt kiểm duyệt bằng AI.");
        return "redirect:/admin/banned-words#ai";
    }

    // Thử một câu xem AI phân loại thế nào (không lưu gì)
    @PostMapping("/admin/banned-words/ai-test")
    public String testAi(@RequestParam(required = false) String text, RedirectAttributes redirect) {
        String value = text == null ? "" : text.strip();
        if (value.isEmpty() || value.length() > 255) {
            redirect.addFlashAttribute("formError", "Nhập câu thử từ 1 đến 255 ký tự.");
            return "redirect:/admin/banned-words#ai";
        }
        redirect.addFlashAttribute("aiText", value);
        try {
            var verdict = moderator.classify("Bình luận: " + value);
            redirect.addFlashAttribute("aiVerdict", verdict);
        } catch (GeminiClient.AiException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/banned-words#ai";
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
