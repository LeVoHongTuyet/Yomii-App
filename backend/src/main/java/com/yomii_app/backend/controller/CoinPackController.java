package com.yomii_app.backend.controller;

import com.yomii_app.backend.entity.CoinPack;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

// Gói xu (TT6): giá tiền, thứ tự, bật/tắt. Số xu luôn bằng số tiền (1đ = 1 xu). Giao dịch cũ giữ tên gói và số tiền lúc mua nên sửa/xóa gói không ảnh hưởng.
@Controller
public class CoinPackController {
    static final long MIN_PRICE = 10_000;      // VNPay nhận tối thiểu 10.000đ
    static final long MAX_PRICE = 50_000_000;

    private final EntityManager entities;

    public CoinPackController(EntityManager entities) {
        this.entities = entities;
    }

    @GetMapping({"/admin/coin-packs", "/admin/coin-packs.html"})
    public String list(Model model) {
        model.addAttribute("packs", entities.createQuery("select p from CoinPack p order by p.sortOrder, p.price", CoinPack.class)
                .getResultList());
        return "admin/coin-packs";
    }

    @PostMapping("/admin/coin-packs")
    @Transactional
    public String create(@RequestParam(required = false) String name, @RequestParam(required = false) Long price,
                         @RequestParam(defaultValue = "0") Integer sortOrder,
                         @RequestParam(defaultValue = "false") boolean active, RedirectAttributes redirect) {
        try {
            CoinPack pack = new CoinPack();
            fill(pack, name, price, sortOrder, active);
            entities.persist(pack);
            redirect.addFlashAttribute("successMessage", "Đã thêm gói \"" + pack.getName() + "\".");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/coin-packs";
    }

    @PostMapping("/admin/coin-packs/{id}/update")
    @Transactional
    public String update(@PathVariable Long id, @RequestParam(required = false) String name,
                         @RequestParam(required = false) Long price,
                         @RequestParam(defaultValue = "0") Integer sortOrder, @RequestParam(defaultValue = "false") boolean active,
                         RedirectAttributes redirect) {
        CoinPack pack = entities.find(CoinPack.class, id);
        if (pack == null) {
            redirect.addFlashAttribute("formError", "Không tìm thấy gói xu.");
            return "redirect:/admin/coin-packs";
        }
        try {
            fill(pack, name, price, sortOrder, active);
            redirect.addFlashAttribute("successMessage", "Đã lưu gói \"" + pack.getName() + "\".");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
        }
        return "redirect:/admin/coin-packs";
    }

    @PostMapping("/admin/coin-packs/{id}/delete")
    @Transactional
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        CoinPack pack = entities.find(CoinPack.class, id);
        if (pack == null) {
            redirect.addFlashAttribute("formError", "Không tìm thấy gói xu.");
        } else {
            entities.remove(pack);
            redirect.addFlashAttribute("successMessage", "Đã xóa gói \"" + pack.getName() + "\".");
        }
        return "redirect:/admin/coin-packs";
    }

    private static void fill(CoinPack pack, String name, Long price, Integer sortOrder, boolean active) {
        String title = name == null ? "" : name.strip();
        if (title.isEmpty() || title.length() > 60) throw new IllegalArgumentException("Tên gói từ 1 đến 60 ký tự.");
        if (price == null || price < MIN_PRICE || price > MAX_PRICE) {
            throw new IllegalArgumentException("Giá gói từ 10.000đ đến 50.000.000đ (VNPay nhận tối thiểu 10.000đ).");
        }
        if (sortOrder == null || sortOrder < 0 || sortOrder > 999) throw new IllegalArgumentException("Thứ tự từ 0 đến 999.");
        pack.setName(title);
        pack.setPrice(price);
        pack.setCoins(price.intValue());
        pack.setSortOrder(sortOrder);
        pack.setActive(active);
    }
}
