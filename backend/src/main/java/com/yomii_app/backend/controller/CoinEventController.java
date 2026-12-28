package com.yomii_app.backend.controller;

import com.yomii_app.backend.payment.CoinEventService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDateTime;

// GA19: đặt khung giờ nhân đôi xu cho điểm danh và nhiệm vụ
@Controller
public class CoinEventController {
    private final CoinEventService events;

    public CoinEventController(CoinEventService events) {
        this.events = events;
    }

    @GetMapping({"/admin/coin-events", "/admin/coin-events.html"})
    public String list(Model model) {
        LocalDateTime now = LocalDateTime.now();
        model.addAttribute("events", events.list());
        model.addAttribute("now", now);
        model.addAttribute("active", events.active(now));
        model.addAttribute("maxMultiplier", CoinEventService.MAX_MULTIPLIER);
        return "admin/coin-events";
    }

    @PostMapping("/admin/coin-events")
    public String create(@RequestParam(required = false) String name, @RequestParam(required = false) Integer multiplier,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endAt,
                         Principal principal, RedirectAttributes redirect) {
        try {
            var event = events.create(name, multiplier, startAt, endAt, principal == null ? null : principal.getName());
            redirect.addFlashAttribute("successMessage", "Đã tạo sự kiện " + event.getName() + " (thưởng x" + event.getMultiplier() + ").");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/coin-events";
    }

    @PostMapping("/admin/coin-events/{id}/stop")
    public String stop(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("successMessage", events.stop(id));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/coin-events";
    }
}
