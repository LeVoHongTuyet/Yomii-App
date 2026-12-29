package com.yomii_app.backend.controller;

import com.yomii_app.backend.contest.ContestService;
import com.yomii_app.backend.entity.Contest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.Arrays;

// Quản trị cuộc thi viết: tạo, xem bài dự thi và số phiếu, công bố giải, hủy
@Controller
public class ContestController {
    private final ContestService contests;

    public ContestController(ContestService contests) {
        this.contests = contests;
    }

    @GetMapping({"/admin/contests", "/admin/contests.html"})
    public String list(@RequestParam(required = false) Long view, Model model) {
        model.addAttribute("contests", contests.adminList());
        model.addAttribute("counts", contests.entryCounts());
        if (view != null) {
            Contest selected = contests.find(view);
            if (selected != null) {
                model.addAttribute("selected", selected);
                model.addAttribute("entries", contests.adminEntries(view));
            }
        }
        return "admin/contests";
    }

    @PostMapping("/admin/contests")
    public String create(@RequestParam(required = false) String title, @RequestParam(required = false) String theme,
                         @RequestParam(required = false) String description,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endAt,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime voteEndAt,
                         @RequestParam(required = false) Integer prize1, @RequestParam(required = false) Integer prize2,
                         @RequestParam(required = false) Integer prize3, @RequestParam(defaultValue = "false") boolean newStoriesOnly,
                         Principal principal, RedirectAttributes redirect) {
        try {
            Contest contest = contests.create(title, theme, description, startAt, endAt, voteEndAt, prize1, prize2, prize3,
                    newStoriesOnly, principal == null ? null : principal.getName());
            redirect.addFlashAttribute("successMessage", "Đã tạo cuộc thi \"" + contest.getTitle() + "\".");
            return "redirect:/admin/contests?view=" + contest.getId();
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
            return "redirect:/admin/contests";
        }
    }

    @PostMapping("/admin/contests/{id}/announce")
    public String announce(@PathVariable Long id, @RequestParam(required = false) Long first, @RequestParam(required = false) Long second,
                           @RequestParam(required = false) Long third, RedirectAttributes redirect) {
        try {
            Contest contest = contests.announce(id, Arrays.asList(first, second, third));
            redirect.addFlashAttribute("successMessage", "Đã công bố kết quả cuộc thi \"" + contest.getTitle() + "\" và trao xu.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/contests?view=" + id;
    }

    @PostMapping("/admin/contests/{id}/stop")
    public String stop(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            Contest contest = contests.stop(id);
            redirect.addFlashAttribute("successMessage", "Đã hủy cuộc thi \"" + contest.getTitle() + "\".");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/contests";
    }
}
