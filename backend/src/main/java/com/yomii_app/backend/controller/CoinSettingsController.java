package com.yomii_app.backend.controller;

import com.yomii_app.backend.payment.CoinSettings;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

// GA13: chỉnh thưởng điểm danh, nhiệm vụ, giá mở khóa chương và giảm giá mở trọn bộ
@Controller
public class CoinSettingsController {
    private final CoinSettings settings;

    public CoinSettingsController(CoinSettings settings) {
        this.settings = settings;
    }

    @GetMapping({"/admin/coin-settings", "/admin/coin-settings.html"})
    public String page(Model model) {
        model.addAttribute("values", settings.snapshot());
        return "admin/coin-settings";
    }

    @PostMapping("/admin/coin-settings")
    public String save(@RequestParam(required = false) Integer unlockPrice, @RequestParam(required = false) String checkinRewards,
                       @RequestParam(required = false) Integer bundleDiscount, @RequestParam(required = false) Integer missionReadTarget,
                       @RequestParam(required = false) Integer missionRead, @RequestParam(required = false) Integer missionComment,
                       @RequestParam(required = false) Integer missionRate, @RequestParam(required = false) Integer vipPrice,
                       @RequestParam(required = false) Integer vipDays, RedirectAttributes redirect) {
        try {
            settings.save(new CoinSettings.Form(unlockPrice, checkinRewards, bundleDiscount, missionReadTarget,
                    missionRead, missionComment, missionRate, vipPrice, vipDays));
            redirect.addFlashAttribute("successMessage", "Đã lưu cài đặt xu. App dùng giá trị mới ngay.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/coin-settings";
    }

    // Phần xu chia cho tác giả tự đăng truyện
    @PostMapping("/admin/coin-settings/writer")
    public String saveWriterShare(@RequestParam(required = false) Integer writerShareDonate,
                                  @RequestParam(required = false) Integer writerShareUnlock, RedirectAttributes redirect) {
        try {
            settings.saveWriterShare(writerShareDonate, writerShareUnlock);
            redirect.addFlashAttribute("successMessage", "Đã lưu tỉ lệ chia xu cho tác giả.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/coin-settings#writer";
    }

    // GA21: ngưỡng cảnh báo bất thường hiện trên Dashboard
    @PostMapping("/admin/coin-settings/alerts")
    public String saveAlerts(@RequestParam(required = false) Integer alertTopup, @RequestParam(required = false) Integer alertFreeCoins,
                             @RequestParam(required = false) Integer alertGiftHour, @RequestParam(required = false) Integer alertComplaints,
                             RedirectAttributes redirect) {
        try {
            settings.saveAlerts(alertTopup, alertFreeCoins, alertGiftHour, alertComplaints);
            redirect.addFlashAttribute("successMessage", "Đã lưu ngưỡng cảnh báo.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/coin-settings#alerts";
    }
}
