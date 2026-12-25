package com.yomii_app.backend.controller;

import com.yomii_app.backend.entity.GiftCode;
import com.yomii_app.backend.payment.GiftCodeService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDateTime;

// GA11: tạo mã quà tặng, bật/tắt, xem ai đã dùng
@Controller
public class GiftCodeController {
    private final GiftCodeService gifts;

    public GiftCodeController(GiftCodeService gifts) {
        this.gifts = gifts;
    }

    @GetMapping({"/admin/gift-codes", "/admin/gift-codes.html"})
    public String list(@RequestParam(required = false) Long view, Model model) {
        model.addAttribute("codes", gifts.list());
        if (view != null) {
            GiftCode selected = gifts.find(view);
            if (selected != null) {
                model.addAttribute("selected", selected);
                model.addAttribute("redemptions", gifts.redemptions(view));
            }
        }
        return "admin/gift-codes";
    }

    @PostMapping("/admin/gift-codes")
    public String create(@RequestParam(required = false) String code, @RequestParam(required = false) Integer coins,
                         @RequestParam(required = false) Integer maxUses,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime expiresAt,
                         @RequestParam(required = false) String note, Principal principal, RedirectAttributes redirect) {
        try {
            GiftCode gift = gifts.create(code, coins, maxUses, expiresAt, note, principal == null ? null : principal.getName());
            redirect.addFlashAttribute("successMessage", "Đã tạo mã " + gift.getCode() + " (" + gift.getCoins() + " xu).");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/gift-codes";
    }

    @PostMapping("/admin/gift-codes/{id}/toggle")
    public String toggle(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            GiftCode gift = gifts.toggle(id);
            redirect.addFlashAttribute("successMessage", (gift.getActive() ? "Đã bật lại mã " : "Đã tắt mã ") + gift.getCode() + ".");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/gift-codes";
    }
}
